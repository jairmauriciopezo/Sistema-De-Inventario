package com.inventario.carga;

import com.inventario.carga.dto.FilaCarga;
import com.inventario.carga.dto.ProblemaCarga;
import com.inventario.carga.dto.ResultadoCarga;
import com.inventario.carga.dto.VistaPreviaCarga;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.Sku;
import com.inventario.common.ConflictoDeCatalogo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** US-01 and US-02: preview and all-or-nothing import of the catalogue. */
@Service
public class CargaMasivaService {

    private final LectorDePlantilla lector;
    private final ValidadorDeCarga validador;
    private final ProductoRepository productoRepository;

    public CargaMasivaService(LectorDePlantilla lector,
                              ValidadorDeCarga validador,
                              ProductoRepository productoRepository) {
        this.lector = lector;
        this.validador = validador;
        this.productoRepository = productoRepository;
    }

    /** US-01: totals and problems, before anything is written. */
    @Transactional(readOnly = true)
    public VistaPreviaCarga vistaPrevia(InputStream archivo, InputStream imagenes) {
        List<FilaCarga> filas = lector.leer(archivo);
        Set<String> enZip = imagenes == null ? null : nombresDelZip(imagenes);
        ValidadorDeCarga.Resultado resultado = validador.validar(filas, enZip);

        return new VistaPreviaCarga(
                contarProductos(filas), filas.size(), filas.size(),
                resultado.errores(), resultado.advertencias());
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
        Set<String> enZip = imagenes == null ? null : nombresDelZip(imagenes);
        ValidadorDeCarga.Resultado resultado = validador.validar(filas, enZip);

        if (!resultado.errores().isEmpty()) {
            ProblemaCarga primero = resultado.errores().getFirst();
            throw new ConflictoDeCatalogo(
                    "El archivo tiene " + resultado.errores().size()
                            + " error(es) y no se guardó ninguna fila. El primero, en la fila "
                            + primero.filas().getFirst() + ": " + primero.mensaje());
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

        // No movement is written: US-01 ends with every SKU at stock zero, and
        // stock zero is the absence of movements, not a movement of zero.
        int skus = filas.size();
        return new ResultadoCarga(porCodigo.size(), skus);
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

    /**
     * The names inside the images ZIP, lowercased. Only the names: unpacking,
     * resizing and storing the images is US-03. US-02 needs this much to tell
     * the person that a foto_archivo points at nothing.
     */
    private Set<String> nombresDelZip(InputStream imagenes) {
        Set<String> nombres = new LinkedHashSet<>();
        try (ZipInputStream zip = new ZipInputStream(imagenes)) {
            ZipEntry entrada;
            while ((entrada = zip.getNextEntry()) != null) {
                if (entrada.isDirectory()) {
                    continue;
                }
                String nombre = entrada.getName();
                // US-03 accepts a ZIP without subfolders; tolerate one anyway
                // rather than reporting every photo as missing.
                int barra = nombre.lastIndexOf('/');
                nombres.add(nombre.substring(barra + 1).trim().toLowerCase(Locale.ROOT));
            }
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("No se pudo leer el ZIP de imágenes.");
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
