package com.inventario.carga;

import com.inventario.carga.dto.FilaCarga;
import com.inventario.carga.dto.ProblemaCarga;
import com.inventario.carga.dto.ResultadoCarga;
import com.inventario.carga.dto.VistaPreviaCarga;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.Sku;
import com.inventario.common.ConflictoDeCatalogo;
import com.inventario.imagenes.ImagenService;
import com.inventario.publicacion.Canal;
import com.inventario.publicacion.CanalRepository;
import com.inventario.publicacion.Publicacion;
import com.inventario.publicacion.PublicacionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** US-01 and US-02: preview and all-or-nothing import of the catalogue. */
@Service
public class CargaMasivaService {

    private final LectorDePlantilla lector;
    private final ValidadorDeCarga validador;
    private final ProductoRepository productoRepository;
    private final ImagenService imagenService;
    private final CanalRepository canalRepository;
    private final PublicacionRepository publicacionRepository;

    public CargaMasivaService(LectorDePlantilla lector,
                              ValidadorDeCarga validador,
                              ProductoRepository productoRepository,
                              ImagenService imagenService,
                              CanalRepository canalRepository,
                              PublicacionRepository publicacionRepository) {
        this.lector = lector;
        this.validador = validador;
        this.productoRepository = productoRepository;
        this.imagenService = imagenService;
        this.canalRepository = canalRepository;
        this.publicacionRepository = publicacionRepository;
    }

    /** US-01: totals and problems, before anything is written. */
    @Transactional(readOnly = true)
    public VistaPreviaCarga vistaPrevia(InputStream archivo, InputStream imagenes) {
        List<FilaCarga> filas = lector.leer(archivo);

        List<ImagenService.ImagenDelZip> delZip =
                imagenes == null ? List.of() : imagenService.leerZip(imagenes);
        Set<String> enZip = imagenes == null ? null : nombres(delZip);

        ValidadorDeCarga.Resultado resultado = validador.validar(filas, enZip);

        // US-03 rejects an image for reasons the spreadsheet cannot show -- its
        // size, its format. They belong in the same preview: finding out after
        // the catalogue was written would mean fixing it twice.
        List<ProblemaCarga> errores = new ArrayList<>(resultado.errores());
        errores.addAll(imagenService.revisar(delZip));

        return new VistaPreviaCarga(
                contarProductos(filas), filas.size(), filas.size(),
                errores, resultado.advertencias());
    }

    /**
     * US-01: all or nothing. The whole method is one transaction, so a failure
     * on the last row leaves nothing behind from the first.
     *
     * <p>The file is validated again here and not trusted from the preview: the
     * catalogue may have changed between the two calls, and the preview is a
     * courtesy, not a lock.
     */
    @Transactional
    public ResultadoCarga importar(InputStream archivo, InputStream imagenes) {
        List<FilaCarga> filas = lector.leer(archivo);

        List<ImagenService.ImagenDelZip> delZip =
                imagenes == null ? List.of() : imagenService.leerZip(imagenes);
        Set<String> enZip = imagenes == null ? null : nombres(delZip);

        ValidadorDeCarga.Resultado resultado = validador.validar(filas, enZip);
        List<ProblemaCarga> errores = new ArrayList<>(resultado.errores());
        errores.addAll(imagenService.revisar(delZip));

        if (!errores.isEmpty()) {
            ProblemaCarga primero = errores.getFirst();
            String donde = primero.filas().isEmpty()
                    ? "En " + primero.columna()
                    : "El primero, en la fila " + primero.filas().getFirst();
            throw new ConflictoDeCatalogo(
                    "El archivo tiene " + errores.size()
                            + " error(es) y no se guardó ninguna fila. " + donde + ": " + primero.mensaje());
        }

        Map<String, Producto> porCodigo = new LinkedHashMap<>();
        for (FilaCarga fila : filas) {
            Producto producto = porCodigo.computeIfAbsent(
                    fila.productoCodigo().trim().toLowerCase(Locale.ROOT), clave -> {
                        Producto nuevo = new Producto();
                        nuevo.setCodigo(fila.productoCodigo().trim());
                        nuevo.setNombre(fila.nombre().trim());
                        nuevo.setMarca(limpiar(fila.marca()));
                        return nuevo;
                    });
            producto.agregarSku(construir(fila));
        }

        productoRepository.saveAll(porCodigo.values());
        guardarPrecios(filas, porCodigo);

        // US-03: the photos land in the same transaction, so a rejected image
        // rolls the catalogue back with it.
        int fotos = imagenService.asociar(delZip).asociadas();

        // No movement is written: US-01 ends with every SKU at stock zero, and
        // stock zero is the absence of movements, not a movement of zero.
        return new ResultadoCarga(porCodigo.size(), filas.size(), fotos);
    }

    /**
     * The prices the business already keeps in its spreadsheet, as publicacion
     * rows carrying a price and nothing else. No tope, no reserva, no push: the
     * published quantity is calculated (rule 4) and the sync is E5.
     */
    private void guardarPrecios(List<FilaCarga> filas, Map<String, Producto> porCodigo) {
        Map<String, Canal> canales = new LinkedHashMap<>();
        for (Canal canal : canalRepository.findAllByOrderByNombreAsc()) {
            canales.put(canal.getCodigo(), canal);
        }

        for (FilaCarga fila : filas) {
            if (fila.precios().isEmpty()) {
                continue;
            }
            Producto producto = porCodigo.get(fila.productoCodigo().trim().toLowerCase(Locale.ROOT));
            Sku sku = producto.getSkus().stream()
                    .filter(s -> s.getSku().equalsIgnoreCase(fila.sku().trim()))
                    .findFirst().orElseThrow();

            fila.precios().forEach((codigoCanal, valor) -> {
                Canal canal = canales.get(codigoCanal);
                if (canal == null) {
                    return;
                }
                Publicacion publicacion = new Publicacion();
                publicacion.setSku(sku);
                publicacion.setCanal(canal);
                publicacion.setPrecio(new BigDecimal(valor.replace(",", ".").trim()));
                publicacionRepository.save(publicacion);
            });
        }
    }

    private Sku construir(FilaCarga fila) {
        Sku sku = new Sku();
        sku.setSku(fila.sku().trim());
        sku.setUpc(limpiar(fila.upc()));
        sku.setVarianteNombre(fila.esVariante() ? limpiar(fila.varianteNombre()) : null);
        sku.setVarianteValor(fila.esVariante() ? limpiar(fila.varianteValor()) : null);
        return sku;
    }

    private int contarProductos(List<FilaCarga> filas) {
        Set<String> codigos = new LinkedHashSet<>();
        for (FilaCarga fila : filas) {
            if (fila.productoCodigo() != null && !fila.productoCodigo().isBlank()) {
                codigos.add(fila.productoCodigo().trim().toLowerCase(Locale.ROOT));
            }
        }
        return codigos.size();
    }

    /** The file names in the ZIP, lowercased, for the foto_archivo check of US-02. */
    private Set<String> nombres(List<ImagenService.ImagenDelZip> imagenes) {
        Set<String> nombres = new LinkedHashSet<>();
        for (ImagenService.ImagenDelZip imagen : imagenes) {
            nombres.add(imagen.nombre().trim().toLowerCase(Locale.ROOT));
        }
        return nombres;
    }

    private static String limpiar(String valor) {
        if (valor == null) {
            return null;
        }
        String recortado = valor.trim();
        return recortado.isEmpty() ? null : recortado;
    }

    /** US-01: the official template, emitted so it is a file and not a guess. */
    public byte[] plantilla() {
        return GeneradorDePlantilla.generar();
    }
}
