package com.inventario.imagenes;

import com.inventario.archivos.AlmacenDeArchivos;
import com.inventario.carga.dto.ProblemaCarga;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.common.ConflictoDeCatalogo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * US-03: the catalogue photos.
 *
 * <p>Each image attaches to the producto whose codigo matches the FILE NAME,
 * which is what the story says. The three sizes hang off the producto and not
 * off each SKU, because "todas las variantes de un producto comparten la misma
 * imagen".
 */
@Service
public class ImagenService {

    /** US-03 accepts JPG and PNG. */
    private static final List<String> EXTENSIONES = List.of(".jpg", ".jpeg", ".png");

    public record ImagenDelZip(String nombre, String codigo, String extension, byte[] contenido) {
    }

    public record Resultado(int asociadas, List<ProblemaCarga> problemas) {
    }

    private final AlmacenDeArchivos almacen;
    private final ProcesadorDeImagenes procesador;
    private final ProductoRepository productoRepository;

    public ImagenService(AlmacenDeArchivos almacen,
                         ProcesadorDeImagenes procesador,
                         ProductoRepository productoRepository) {
        this.almacen = almacen;
        this.procesador = procesador;
        this.productoRepository = productoRepository;
    }

    /**
     * Reads the ZIP without touching anything. Used by the preview of US-01 so
     * a rejected image is reported before the catalogue is written.
     */
    public List<ImagenDelZip> leerZip(InputStream entrada) {
        List<ImagenDelZip> imagenes = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(entrada)) {
            ZipEntry entrada2;
            while ((entrada2 = zip.getNextEntry()) != null) {
                if (entrada2.isDirectory()) {
                    continue;
                }
                String nombre = entrada2.getName();
                // US-03: "sin subcarpetas". A ZIP made by right-clicking a
                // folder nests everything, and reporting 200 missing photos
                // instead of that one fact would be useless.
                if (nombre.contains("/") || nombre.contains("\\")) {
                    throw new ConflictoDeCatalogo(
                            "El ZIP tiene subcarpetas. Comprime las imágenes sueltas, sin carpeta.");
                }
                if (nombre.startsWith("__MACOSX") || nombre.startsWith(".")) {
                    continue;
                }

                String extension = extensionDe(nombre);
                byte[] contenido = leerTodo(zip);
                imagenes.add(new ImagenDelZip(nombre, sinExtension(nombre), extension, contenido));
            }
        } catch (IOException ex) {
            throw new ConflictoDeCatalogo("No se pudo leer el ZIP de imágenes.");
        }
        return imagenes;
    }

    /** US-03: every rule that can reject an image, without storing anything. */
    public List<ProblemaCarga> revisar(List<ImagenDelZip> imagenes) {
        List<ProblemaCarga> problemas = new ArrayList<>();

        Map<String, List<ImagenDelZip>> porCodigo = new LinkedHashMap<>();
        for (ImagenDelZip imagen : imagenes) {
            if (imagen.extension() == null) {
                problemas.add(ProblemaCarga.en(List.of(), imagen.nombre(),
                        "'" + imagen.nombre() + "' no es JPG ni PNG."));
                continue;
            }
            porCodigo.computeIfAbsent(imagen.codigo().toLowerCase(Locale.ROOT), k -> new ArrayList<>())
                    .add(imagen);

            try {
                ProcesadorDeImagenes.Medidas medidas = procesador.medir(imagen.contenido());
                if (medidas.ancho() < ProcesadorDeImagenes.LADO_MINIMO
                        || medidas.alto() < ProcesadorDeImagenes.LADO_MINIMO) {
                    problemas.add(ProblemaCarga.en(List.of(), imagen.nombre(),
                            "'" + imagen.nombre() + "' mide " + medidas.ancho() + "x" + medidas.alto()
                                    + " y el mínimo es " + ProcesadorDeImagenes.LADO_MINIMO + "x"
                                    + ProcesadorDeImagenes.LADO_MINIMO + "."));
                }
            } catch (ConflictoDeCatalogo ex) {
                problemas.add(ProblemaCarga.en(List.of(), imagen.nombre(), ex.getMessage()));
            }
        }

        porCodigo.forEach((codigo, mismas) -> {
            if (mismas.size() > 1) {
                problemas.add(ProblemaCarga.en(List.of(), "imagenes",
                        "Hay " + mismas.size() + " imágenes para el código '" + mismas.getFirst().codigo()
                                + "'. Cada producto lleva una sola foto."));
            }
        });

        return problemas;
    }

    /**
     * Stores the three sizes and points the producto at them. Called inside the
     * import transaction of US-01, so a failure here rolls the catalogue back
     * with it.
     */
    @Transactional
    public Resultado asociar(List<ImagenDelZip> imagenes) {
        List<ProblemaCarga> problemas = revisar(imagenes);
        if (!problemas.isEmpty()) {
            return new Resultado(0, problemas);
        }

        int asociadas = 0;
        for (ImagenDelZip imagen : imagenes) {
            Producto producto = productoRepository.findByCodigoIgnoreCase(imagen.codigo()).orElse(null);
            if (producto == null) {
                problemas.add(ProblemaCarga.en(List.of(), imagen.nombre(),
                        "No hay ningún producto con el código '" + imagen.codigo() + "'."));
                continue;
            }

            guardarEn(producto, imagen);
            asociadas++;
        }

        return new Resultado(asociadas, problemas);
    }

    private void guardarEn(Producto producto, ImagenDelZip imagen) {
        String formato = imagen.extension().equals(".png") ? "png" : "jpg";
        String base = "productos/" + producto.getCodigo().toLowerCase(Locale.ROOT);

        // The original is kept as US-03 asks: the two rendered sizes can always
        // be regenerated from it, and a re-render never has to ask the business
        // for the photos again.
        String urlOriginal = almacen.guardar(base + "/original" + imagen.extension(),
                imagen.contenido(), tipoDe(formato));
        String urlGrande = almacen.guardar(base + "/1000." + formato,
                procesador.redimensionar(imagen.contenido(), ProcesadorDeImagenes.LADO_GRANDE, formato),
                tipoDe(formato));
        String urlChica = almacen.guardar(base + "/400." + formato,
                procesador.redimensionar(imagen.contenido(), ProcesadorDeImagenes.LADO_CHICO, formato),
                tipoDe(formato));

        producto.setFotoOriginalUrl(urlOriginal);
        producto.setFoto1000Url(urlGrande);
        producto.setFoto400Url(urlChica);
    }

    private static String tipoDe(String formato) {
        return formato.equals("png") ? "image/png" : "image/jpeg";
    }

    private static String extensionDe(String nombre) {
        String minusculas = nombre.toLowerCase(Locale.ROOT);
        return EXTENSIONES.stream().filter(minusculas::endsWith).findFirst().orElse(null);
    }

    private static String sinExtension(String nombre) {
        int punto = nombre.lastIndexOf('.');
        return punto <= 0 ? nombre : nombre.substring(0, punto);
    }

    private static byte[] leerTodo(InputStream entrada) throws IOException {
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            entrada.transferTo(salida);
            return salida.toByteArray();
        }
    }
}
