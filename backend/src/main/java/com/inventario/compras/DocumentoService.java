package com.inventario.compras;

import com.inventario.archivos.AlmacenDeArchivos;
import com.inventario.catalogo.Sku;
import com.inventario.catalogo.SkuRepository;
import com.inventario.common.ConflictoDeCatalogo;
import com.inventario.common.NoEncontrado;
import com.inventario.compras.dto.DocumentoResponse;
import com.inventario.compras.dto.GuardarDocumentoRequest;
import com.inventario.compras.dto.GuardarLineaRequest;
import com.inventario.usuario.Usuario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * US-11: the supplier's guía or factura.
 *
 * <p>Nothing here writes a movement. A documento in BORRADOR does not touch
 * stock -- confirming it is US-12, and that is the only place entries are born.
 */
@Service
public class DocumentoService {

    private static final List<String> EXTENSIONES = List.of(".pdf", ".jpg", ".jpeg", ".png");

    private final DocumentoRepository documentoRepository;
    private final ProveedorRepository proveedorRepository;
    private final SkuRepository skuRepository;
    private final AlmacenDeArchivos almacen;

    public DocumentoService(DocumentoRepository documentoRepository,
                            ProveedorRepository proveedorRepository,
                            SkuRepository skuRepository,
                            AlmacenDeArchivos almacen) {
        this.documentoRepository = documentoRepository;
        this.proveedorRepository = proveedorRepository;
        this.skuRepository = skuRepository;
        this.almacen = almacen;
    }

    @Transactional(readOnly = true)
    public List<DocumentoResponse> listar() {
        return documentoRepository.findAllByOrderByFechaEmisionDescCreadoEnDesc().stream()
                .map(DocumentoResponse::resumen).toList();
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

        reemplazarLineas(documento, peticion.lineas());
        return DocumentoResponse.de(documentoRepository.save(documento));
    }

    /** US-12: a confirmed document cannot be edited, only voided. */
    @Transactional
    public DocumentoResponse actualizar(UUID id, GuardarDocumentoRequest peticion) {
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

        reemplazarLineas(documento, peticion.lineas());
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

    private void reemplazarLineas(Documento documento, List<GuardarLineaRequest> lineas) {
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
