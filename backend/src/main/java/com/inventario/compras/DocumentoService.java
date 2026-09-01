package com.inventario.compras;

import com.inventario.archivos.AlmacenDeArchivos;
import com.inventario.catalogo.Sku;
import com.inventario.catalogo.SkuRepository;
import com.inventario.common.ConflictoDeCatalogo;
import com.inventario.common.NoEncontrado;
import com.inventario.compras.dto.DocumentoResponse;
import com.inventario.compras.dto.GuardarDocumentoRequest;
import com.inventario.compras.dto.GuardarLineaRequest;
import com.inventario.movimiento.CanalOrigen;
import com.inventario.movimiento.Movimiento;
import com.inventario.movimiento.MovimientoRepository;
import com.inventario.movimiento.MovimientoService;
import com.inventario.movimiento.TipoMovimiento;
import com.inventario.publicacion.EvaluacionPublicacionService;
import com.inventario.publicacion.dto.CambioDePublicacion;
import com.inventario.usuario.Usuario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * US-11: the supplier's guía or factura.
 *
 * <p>A documento in BORRADOR does not touch stock. Confirming it (US-12) is
 * the one transition that emits movements, and voiding it emits their inverses;
 * both go through MovimientoService, which stays the only writer of the ledger.
 */
@Service
public class DocumentoService {

    private static final List<String> EXTENSIONES = List.of(".pdf", ".jpg", ".jpeg", ".png");

    private final DocumentoRepository documentoRepository;
    private final ProveedorRepository proveedorRepository;
    private final SkuRepository skuRepository;
    private final AlmacenDeArchivos almacen;
    private final MovimientoRepository movimientoRepository;
    private final MovimientoService movimientoService;
    private final MapeoCodigoProveedorService mapeoService;
    private final EvaluacionPublicacionService evaluacionPublicacion;

    public DocumentoService(DocumentoRepository documentoRepository,
                            ProveedorRepository proveedorRepository,
                            SkuRepository skuRepository,
                            AlmacenDeArchivos almacen,
                            MovimientoRepository movimientoRepository,
                            MovimientoService movimientoService,
                            MapeoCodigoProveedorService mapeoService,
                            EvaluacionPublicacionService evaluacionPublicacion) {
        this.documentoRepository = documentoRepository;
        this.proveedorRepository = proveedorRepository;
        this.skuRepository = skuRepository;
        this.almacen = almacen;
        this.movimientoRepository = movimientoRepository;
        this.movimientoService = movimientoService;
        this.mapeoService = mapeoService;
        this.evaluacionPublicacion = evaluacionPublicacion;
    }

    @Transactional(readOnly = true)
    public List<DocumentoResponse> listar() {
        return conTotales(documentoRepository.findAllByOrderByFechaEmisionDescCreadoEnDesc());
    }

    /** The listing shows the amount, so the totals come aggregated in one query. */
    List<DocumentoResponse> conTotales(List<Documento> documentos) {
        if (documentos.isEmpty()) {
            return List.of();
        }
        Map<UUID, BigDecimal> totales = new HashMap<>();
        for (Object[] fila : documentoRepository.totalesDe(
                documentos.stream().map(Documento::getId).toList())) {
            totales.put((UUID) fila[0], (BigDecimal) fila[1]);
        }
        return documentos.stream()
                .map(documento -> DocumentoResponse.resumen(documento,
                        totales.getOrDefault(documento.getId(), BigDecimal.ZERO)))
                .toList();
    }

    /**
     * Returns the DTO and not the entity: a line names its producto, and mapping
     * that after the transaction closes fails with open-in-view off.
     */
    @Transactional(readOnly = true)
    public DocumentoResponse ver(UUID id) {
        return DocumentoResponse.de(buscar(id));
    }

    @Transactional(readOnly = true)
    public Documento buscar(UUID id) {
        return documentoRepository.findWithLineasById(id)
                .orElseThrow(() -> new NoEncontrado("No existe ese documento."));
    }

    @Transactional
    public DocumentoResponse crear(GuardarDocumentoRequest peticion, Usuario usuario) {
        Proveedor proveedor = proveedorRepository.findById(peticion.proveedorId())
                .orElseThrow(() -> new NoEncontrado("No existe ese proveedor."));

        String numero = peticion.numero().trim();
        if (documentoRepository.existsByProveedorIdAndTipoDocumentoAndNumeroIgnoreCase(
                proveedor.getId(), peticion.tipoDocumento(), numero)) {
            throw new ConflictoDeCatalogo("Ya hay un documento " + peticion.tipoDocumento()
                    + " con el número '" + numero + "' de " + proveedor.getRazonSocial() + ".");
        }

        Documento documento = new Documento();
        documento.setProveedor(proveedor);
        documento.setTipoDocumento(peticion.tipoDocumento());
        documento.setNumero(numero);
        documento.setFechaEmision(peticion.fechaEmision());
        documento.setEstado(EstadoDocumento.BORRADOR);
        documento.setCreadoPor(usuario);

        reemplazarLineas(documento, peticion.lineas(), usuario);
        return DocumentoResponse.de(documentoRepository.save(documento));
    }

    /** US-12: a confirmed document cannot be edited, only voided. */
    @Transactional
    public DocumentoResponse actualizar(UUID id, GuardarDocumentoRequest peticion, Usuario usuario) {
        Documento documento = buscar(id);
        exigirBorrador(documento);

        String numero = peticion.numero().trim();
        boolean cambioLaClave = !documento.getNumero().equalsIgnoreCase(numero)
                || documento.getTipoDocumento() != peticion.tipoDocumento()
                || !documento.getProveedor().getId().equals(peticion.proveedorId());

        if (cambioLaClave && documentoRepository.existsByProveedorIdAndTipoDocumentoAndNumeroIgnoreCase(
                peticion.proveedorId(), peticion.tipoDocumento(), numero)) {
            throw new ConflictoDeCatalogo("Ya hay un documento con ese número para ese proveedor.");
        }

        if (!documento.getProveedor().getId().equals(peticion.proveedorId())) {
            documento.setProveedor(proveedorRepository.findById(peticion.proveedorId())
                    .orElseThrow(() -> new NoEncontrado("No existe ese proveedor.")));
        }
        documento.setTipoDocumento(peticion.tipoDocumento());
        documento.setNumero(numero);
        documento.setFechaEmision(peticion.fechaEmision());

        reemplazarLineas(documento, peticion.lineas(), usuario);
        return DocumentoResponse.de(documento);
    }

    @Transactional
    public void eliminar(UUID id) {
        Documento documento = buscar(id);
        exigirBorrador(documento);
        documentoRepository.delete(documento);
    }

    /** US-11: "se puede adjuntar el archivo escaneado del documento". */
    @Transactional
    public DocumentoResponse adjuntar(UUID id, MultipartFile archivo) {
        Documento documento = buscar(id);
        exigirBorrador(documento);

        if (archivo == null || archivo.isEmpty()) {
            throw new ConflictoDeCatalogo("Adjunta el archivo escaneado.");
        }

        String nombre = archivo.getOriginalFilename() == null
                ? "" : archivo.getOriginalFilename().toLowerCase(Locale.ROOT);
        String extension = EXTENSIONES.stream().filter(nombre::endsWith).findFirst()
                .orElseThrow(() -> new ConflictoDeCatalogo(
                        "El escaneado tiene que ser PDF, JPG o PNG."));

        try {
            String url = almacen.guardar("documentos/" + documento.getId() + "/escaneado" + extension,
                    archivo.getBytes(), archivo.getContentType());
            documento.setArchivoUrl(url);
            return DocumentoResponse.de(documento);
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("No se pudo leer el archivo adjunto.");
        }
    }

    /**
     * US-12: the revised document impacts the inventory.
     *
     * <p>One ENTRADA_COMPRA per line, each carrying the line's cost so US-10
     * can weigh it into the SKU's average. Written through MovimientoService so
     * that the valuation rule lives in one place.
     */
    @Transactional
    public ResultadoConfirmacion confirmar(UUID id, Usuario usuario) {
        Documento documento = buscar(id);
        exigirBorrador(documento);

        if (documento.getLineas().isEmpty()) {
            throw new ConflictoDeCatalogo("Este documento no tiene líneas. No hay nada que ingresar.");
        }

        List<LineaDoc> sinSku = documento.getLineas().stream()
                .filter(linea -> linea.getSku() == null)
                .toList();
        if (!sinSku.isEmpty()) {
            String numeros = sinSku.stream()
                    .map(linea -> String.valueOf(linea.getNumeroLinea()))
                    .reduce((a, b) -> a + ", " + b).orElse("");
            throw new ConflictoDeCatalogo("Asigna el SKU de la línea " + numeros
                    + " antes de confirmar. Sin SKU no se sabe a qué producto entra la mercadería.");
        }

        Set<UUID> skusAfectados = new LinkedHashSet<>();
        for (LineaDoc linea : documento.getLineas()) {
            movimientoService.registrarEntradaDeCompra(linea, usuario);
            skusAfectados.add(linea.getSku().getId());

            // US-13: el código ya se aprendió al guardar la línea con su SKU.
            // Se repite aquí porque una línea puede haber llegado con el SKU
            // resuelto automáticamente y nunca haber pasado por una asignación
            // explícita.
            if (linea.getCodigoProveedor() != null) {
                mapeoService.recordar(documento.getProveedor(), linea.getCodigoProveedor(),
                        linea.getSku(), usuario);
            }
        }

        documento.setEstado(EstadoDocumento.CONFIRMADO);
        documento.setConfirmadoPor(usuario);
        documento.setConfirmadoEn(java.time.OffsetDateTime.now());

        return new ResultadoConfirmacion(DocumentoResponse.de(documento),
                evaluacionPublicacion.evaluar(skusAfectados));
    }

    /**
     * US-12: "anular un documento confirmado genera los movimientos inversos de
     * todas sus líneas".
     *
     * <p>The entries are not deleted -- rule 2 forbids it and the trigger of V6
     * rejects it. Each one gets its inverse, exactly as US-07 corrects any other
     * movement.
     */
    @Transactional
    public ResultadoConfirmacion anular(UUID id, String motivo, Usuario usuario) {
        Documento documento = buscar(id);
        if (documento.getEstado() != EstadoDocumento.CONFIRMADO) {
            throw new ConflictoDeCatalogo(documento.getEstado() == EstadoDocumento.ANULADO
                    ? "Este documento ya está anulado."
                    : "Solo se anula un documento confirmado. Un borrador se elimina.");
        }

        Set<UUID> skusAfectados = new LinkedHashSet<>();
        for (Movimiento entrada : movimientoRepository.entradasVivasDeDocumento(id)) {
            movimientoService.anular(entrada.getId(), motivo, usuario);
            skusAfectados.add(entrada.getSku().getId());
        }

        documento.setEstado(EstadoDocumento.ANULADO);

        return new ResultadoConfirmacion(DocumentoResponse.de(documento),
                evaluacionPublicacion.evaluar(skusAfectados));
    }

    /** The document as it ended up, plus what the channels would have to be told. */
    public record ResultadoConfirmacion(DocumentoResponse documento, List<CambioDePublicacion> publicacion) {
    }

    private void reemplazarLineas(Documento documento, List<GuardarLineaRequest> lineas, Usuario usuario) {
        // orphanRemoval clears the old rows; a draft is a form and its lines are
        // whatever the form last said.
        //
        // The flush is not optional: Hibernate orders inserts before deletes, so
        // without it the new line 1 collides with the old line 1 on the unique
        // (documento_id, numero_linea) index and a plain edit fails.
        boolean habiaLineas = !documento.getLineas().isEmpty();
        documento.getLineas().clear();
        if (habiaLineas) {
            documentoRepository.flush();
        }

        if (lineas == null) {
            return;
        }

        int numero = 1;
        for (GuardarLineaRequest fila : lineas) {
            LineaDoc linea = new LineaDoc();
            linea.setNumeroLinea(numero++);
            linea.setCantidad(fila.cantidad());
            linea.setCostoUnitario(fila.costoUnitario());
            linea.setCodigoProveedor(limpiar(fila.codigoProveedor()));
            linea.setDescripcionOriginal(limpiar(fila.descripcionOriginal()));

            if (fila.skuId() != null) {
                Sku sku = skuRepository.findById(fila.skuId())
                        .orElseThrow(() -> new NoEncontrado("No existe el SKU de una de las líneas."));
                linea.setSku(sku);

                // US-13: "al asignar un SKU a una línea, se guarda la relación
                // entre el código del proveedor y ese SKU" -- al asignarlo, no
                // al confirmar, que es cuando lo dice la historia.
                if (linea.getCodigoProveedor() != null) {
                    mapeoService.recordar(documento.getProveedor(), linea.getCodigoProveedor(),
                            sku, usuario);
                }
            } else if (linea.getCodigoProveedor() != null) {
                // US-13: "en documentos posteriores del mismo proveedor, ese
                // código se resuelve automáticamente". The suggestion only
                // fills a line nobody assigned: an explicit skuId always wins,
                // which is what makes the correction stick.
                mapeoService.resolver(documento.getProveedor().getId(), linea.getCodigoProveedor())
                        .ifPresent(linea::setSku);
            }

            documento.agregarLinea(linea);
        }
    }

    private void exigirBorrador(Documento documento) {
        if (documento.getEstado() != EstadoDocumento.BORRADOR) {
            throw new ConflictoDeCatalogo(
                    "Un documento confirmado no se edita. Anúlalo si hace falta corregirlo.");
        }
    }

    private static String limpiar(String valor) {
        if (valor == null) {
            return null;
        }
        String recortado = valor.trim();
        return recortado.isEmpty() ? null : recortado;
    }
}
