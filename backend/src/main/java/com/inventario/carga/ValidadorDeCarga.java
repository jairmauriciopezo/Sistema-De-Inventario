package com.inventario.carga;

import com.inventario.carga.dto.FilaCarga;
import com.inventario.carga.dto.ProblemaCarga;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.SkuRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * US-02: checks the file before anything is imported.
 *
 * <p>Everything found is reported at once. Stopping at the first problem would
 * make the person fix 200 rows one round-trip at a time.
 */
@Component
public class ValidadorDeCarga {

    public record Resultado(List<ProblemaCarga> errores, List<ProblemaCarga> advertencias) {
    }

    private final SkuRepository skuRepository;
    private final ProductoRepository productoRepository;

    public ValidadorDeCarga(SkuRepository skuRepository, ProductoRepository productoRepository) {
        this.skuRepository = skuRepository;
        this.productoRepository = productoRepository;
    }

    /**
     * @param nombresEnZip entries of the images ZIP, or null when none was sent.
     */
    public Resultado validar(List<FilaCarga> filas, Set<String> nombresEnZip) {
        List<ProblemaCarga> errores = new ArrayList<>();
        List<ProblemaCarga> advertencias = new ArrayList<>();

        camposObligatorios(filas, errores);
        skuRepetido(filas, errores);
        skuYaEnElCatalogo(filas, errores);
        productoIncoherente(filas, errores);
        varianteRepetida(filas, errores);
        varianteMezclada(filas, errores);
        productoYaEnElCatalogo(filas, errores);
        fotoSinArchivo(filas, nombresEnZip, errores);
        fotoQueNoCoincideConElCodigo(filas, errores);
        precioInvalido(filas, errores);
        upcCompartido(filas, advertencias);

        errores.sort(Comparator.comparing(p -> p.filas().getFirst()));
        advertencias.sort(Comparator.comparing(p -> p.filas().getFirst()));
        return new Resultado(errores, advertencias);
    }

    private void camposObligatorios(List<FilaCarga> filas, List<ProblemaCarga> errores) {
        for (FilaCarga fila : filas) {
            if (vacio(fila.productoCodigo())) {
                errores.add(ProblemaCarga.en(fila.numeroFila(), "producto_codigo",
                        "Falta el código del producto."));
            }
            if (vacio(fila.nombre())) {
                errores.add(ProblemaCarga.en(fila.numeroFila(), "nombre", "Falta el nombre."));
            }
            if (vacio(fila.sku())) {
                errores.add(ProblemaCarga.en(fila.numeroFila(), "sku", "Falta el SKU."));
            }
            if (fila.esVariante() && vacio(fila.varianteNombre())) {
                errores.add(ProblemaCarga.en(fila.numeroFila(), "variante_nombre",
                        "La variante '" + fila.varianteValor() + "' no dice de qué es, por ejemplo 'color'."));
            }
        }
    }

    /** US-02: "se rechaza el archivo si existe un SKU repetido". */
    private void skuRepetido(List<FilaCarga> filas, List<ProblemaCarga> errores) {
        agrupar(filas, FilaCarga::sku).forEach((sku, delSku) -> {
            if (delSku.size() > 1) {
                errores.add(ProblemaCarga.en(numeros(delSku), "sku",
                        "El SKU '" + delSku.getFirst().sku() + "' está repetido en el archivo."));
            }
        });
    }

    private void skuYaEnElCatalogo(List<FilaCarga> filas, List<ProblemaCarga> errores) {
        for (FilaCarga fila : filas) {
            if (!vacio(fila.sku()) && skuRepository.existsBySkuIgnoreCase(fila.sku())) {
                errores.add(ProblemaCarga.en(fila.numeroFila(), "sku",
                        "El SKU '" + fila.sku() + "' ya existe en el catálogo."));
            }
        }
    }

    /** US-02: "nombre o marca distintos entre sus filas". */
    private void productoIncoherente(List<FilaCarga> filas, List<ProblemaCarga> errores) {
        agrupar(filas, FilaCarga::productoCodigo).forEach((codigo, delProducto) -> {
            FilaCarga primera = delProducto.getFirst();
            for (FilaCarga fila : delProducto) {
                if (!igual(fila.nombre(), primera.nombre())) {
                    errores.add(ProblemaCarga.en(List.of(primera.numeroFila(), fila.numeroFila()), "nombre",
                            "El producto '" + primera.productoCodigo()
                                    + "' tiene nombres distintos entre sus filas."));
                    break;
                }
            }
            for (FilaCarga fila : delProducto) {
                if (!igual(fila.marca(), primera.marca())) {
                    errores.add(ProblemaCarga.en(List.of(primera.numeroFila(), fila.numeroFila()), "marca",
                            "El producto '" + primera.productoCodigo()
                                    + "' tiene marcas distintas entre sus filas."));
                    break;
                }
            }
        });
    }

    /** US-02: "una variante_valor se repite dentro del mismo producto_codigo". */
    private void varianteRepetida(List<FilaCarga> filas, List<ProblemaCarga> errores) {
        agrupar(filas, FilaCarga::productoCodigo).forEach((codigo, delProducto) -> {
            Map<String, List<FilaCarga>> porVariante = new TreeMap<>();
            for (FilaCarga fila : delProducto) {
                if (fila.esVariante()) {
                    porVariante.computeIfAbsent(clave(fila.varianteValor()), k -> new ArrayList<>()).add(fila);
                }
            }
            porVariante.forEach((valor, mismas) -> {
                if (mismas.size() > 1) {
                    errores.add(ProblemaCarga.en(numeros(mismas), "variante_valor",
                            "La variante '" + mismas.getFirst().varianteValor() + "' está repetida en el producto '"
                                    + mismas.getFirst().productoCodigo() + "'."));
                }
            });
        });
    }

    /**
     * Not spelled out in US-02, but the schema cannot store the result: a
     * producto is either variant-less with one SKU, or all of its rows are named
     * variants. Letting it through would fail on insert, after the preview said
     * the file was fine.
     */
    private void varianteMezclada(List<FilaCarga> filas, List<ProblemaCarga> errores) {
        agrupar(filas, FilaCarga::productoCodigo).forEach((codigo, delProducto) -> {
            long conVariante = delProducto.stream().filter(FilaCarga::esVariante).count();
            if (conVariante > 0 && conVariante < delProducto.size()) {
                errores.add(ProblemaCarga.en(numeros(delProducto), "variante_valor",
                        "El producto '" + delProducto.getFirst().productoCodigo()
                                + "' mezcla filas con y sin variante. O ninguna la tiene, o todas."));
            } else if (conVariante == 0 && delProducto.size() > 1) {
                errores.add(ProblemaCarga.en(numeros(delProducto), "variante_valor",
                        "El producto '" + delProducto.getFirst().productoCodigo()
                                + "' tiene varias filas sin variante. Un producto sin variantes lleva un solo SKU."));
            }
        });
    }

    private void productoYaEnElCatalogo(List<FilaCarga> filas, List<ProblemaCarga> errores) {
        agrupar(filas, FilaCarga::productoCodigo).forEach((codigo, delProducto) -> {
            String valor = delProducto.getFirst().productoCodigo();
            if (!vacio(valor) && productoRepository.existsByCodigoIgnoreCase(valor)) {
                errores.add(ProblemaCarga.en(delProducto.getFirst().numeroFila(), "producto_codigo",
                        "El producto '" + valor + "' ya existe en el catálogo."));
            }
        });
    }

    /** US-02: "una foto_archivo referenciada que no existe en el ZIP de imagenes". */
    private void fotoSinArchivo(List<FilaCarga> filas, Set<String> nombresEnZip, List<ProblemaCarga> errores) {
        for (FilaCarga fila : filas) {
            if (vacio(fila.fotoArchivo())) {
                continue;
            }
            if (nombresEnZip == null) {
                errores.add(ProblemaCarga.en(fila.numeroFila(), "foto_archivo",
                        "La fila referencia la foto '" + fila.fotoArchivo()
                                + "' pero no se adjuntó ningún ZIP de imágenes."));
            } else if (!nombresEnZip.contains(clave(fila.fotoArchivo()))) {
                errores.add(ProblemaCarga.en(fila.numeroFila(), "foto_archivo",
                        "La foto '" + fila.fotoArchivo() + "' no está en el ZIP de imágenes."));
            }
        }
    }

    /**
     * The backlog pulls in two directions here: US-02 checks that foto_archivo
     * exists in the ZIP, while US-03 attaches each image to the producto whose
     * producto_codigo matches the FILE NAME. If the two disagree the file passes
     * validation and the photo then attaches to nothing, silently. Saying so is
     * better than letting it happen.
     */
    private void fotoQueNoCoincideConElCodigo(List<FilaCarga> filas, List<ProblemaCarga> errores) {
        for (FilaCarga fila : filas) {
            if (vacio(fila.fotoArchivo()) || vacio(fila.productoCodigo())) {
                continue;
            }
            String base = sinExtension(fila.fotoArchivo());
            if (!igual(base, fila.productoCodigo())) {
                errores.add(ProblemaCarga.en(fila.numeroFila(), "foto_archivo",
                        "La foto '" + fila.fotoArchivo() + "' no coincide con el código '"
                                + fila.productoCodigo() + "'. La imagen se asocia por el nombre del archivo, "
                                + "así que debería llamarse '" + fila.productoCodigo() + "' más su extensión."));
            }
        }
    }

    /** Prices arrive as text from the sheet; anything unreadable is an error. */
    private void precioInvalido(List<FilaCarga> filas, List<ProblemaCarga> errores) {
        for (FilaCarga fila : filas) {
            fila.precios().forEach((canal, valor) -> {
                String columna = "precio_" + canal.toLowerCase(Locale.ROOT);
                try {
                    BigDecimal precio = new BigDecimal(valor.replace(",", ".").trim());
                    if (precio.signum() < 0) {
                        errores.add(ProblemaCarga.en(fila.numeroFila(), columna,
                                "El precio no puede ser negativo."));
                    }
                } catch (NumberFormatException ex) {
                    errores.add(ProblemaCarga.en(fila.numeroFila(), columna,
                            "'" + valor + "' no es un precio válido."));
                }
            });
        }
    }

    private static String sinExtension(String nombre) {
        int punto = nombre.lastIndexOf('.');
        return punto <= 0 ? nombre : nombre.substring(0, punto);
    }

    /**
     * US-02: two SKUs sharing a UPC is a WARNING, never a rejection. Rule 10
     * expects it -- three colours of one frame usually carry the manufacturer's
     * single barcode -- and US-16 and US-31 are built to ask which one.
     */
    private void upcCompartido(List<FilaCarga> filas, List<ProblemaCarga> advertencias) {
        agrupar(filas, FilaCarga::upc).forEach((upc, mismas) -> {
            if (mismas.size() > 1) {
                advertencias.add(ProblemaCarga.en(numeros(mismas), "upc",
                        "El UPC '" + mismas.getFirst().upc() + "' se repite en "
                                + mismas.size() + " SKUs. Se permite, pero al escanearlo habrá que elegir."));
            }
        });
    }

    // ---- helpers ----------------------------------------------------------

    private Map<String, List<FilaCarga>> agrupar(List<FilaCarga> filas,
                                                 java.util.function.Function<FilaCarga, String> campo) {
        Map<String, List<FilaCarga>> porClave = new LinkedHashMap<>();
        for (FilaCarga fila : filas) {
            String valor = campo.apply(fila);
            if (!vacio(valor)) {
                porClave.computeIfAbsent(clave(valor), k -> new ArrayList<>()).add(fila);
            }
        }
        return porClave;
    }

    private List<Integer> numeros(List<FilaCarga> filas) {
        return filas.stream().map(FilaCarga::numeroFila).sorted().toList();
    }

    private static String clave(String valor) {
        return valor.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }

    private static boolean igual(String uno, String otro) {
        if (vacio(uno) && vacio(otro)) {
            return true;
        }
        if (vacio(uno) || vacio(otro)) {
            return false;
        }
        return Objects.equals(clave(uno), clave(otro));
    }
}
