package com.inventario.imagenes;

import com.inventario.LimpiezaDeDatos;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.publicacion.PublicacionRepository;
import com.inventario.seguridad.SoporteSeguridadTest;
import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.UsuarioRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-03: carga de imágenes. */
@SpringBootTest(properties = "inventario.imagenes.ruta=${java.io.tmpdir}/inventario-us03")
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class ImagenesApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private PublicacionRepository publicacionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private static final String[] ENCABEZADOS = {
            "producto_codigo", "nombre", "marca", "sku", "upc",
            "variante_nombre", "variante_valor", "foto_archivo",
            "precio_web", "precio_falabella", "precio_ripley"};

    @BeforeEach
    void sembrar() {
        limpieza.todo();
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
    }

    private MockHttpSession sesion() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"operador\",\"password\":\"%s\"}"
                                .formatted(SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    static byte[] imagen(int ancho, int alto, String formato) throws Exception {
        BufferedImage lienzo = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        Graphics2D pincel = lienzo.createGraphics();
        pincel.setColor(Color.DARK_GRAY);
        pincel.fillRect(0, 0, ancho, alto);
        pincel.dispose();
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            ImageIO.write(lienzo, formato, salida);
            return salida.toByteArray();
        }
    }

    private record Entrada(String nombre, byte[] contenido) {
    }

    private MockMultipartFile zipDe(Entrada... entradas) throws Exception {
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(salida)) {
            for (Entrada entrada : entradas) {
                zip.putNextEntry(new ZipEntry(entrada.nombre()));
                zip.write(entrada.contenido());
                zip.closeEntry();
            }
            zip.finish();
            return new MockMultipartFile("imagenes", "fotos.zip", "application/zip", salida.toByteArray());
        }
    }

    private MockMultipartFile hoja(String[]... filas) throws Exception {
        try (Workbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("productos");
            Row encabezado = hoja.createRow(0);
            for (int i = 0; i < ENCABEZADOS.length; i++) {
                encabezado.createCell(i).setCellValue(ENCABEZADOS[i]);
            }
            for (int f = 0; f < filas.length; f++) {
                Row fila = hoja.createRow(f + 1);
                for (int c = 0; c < filas[f].length; c++) {
                    if (filas[f][c] != null) {
                        fila.createCell(c).setCellValue(filas[f][c]);
                    }
                }
            }
            libro.write(salida);
            return new MockMultipartFile("archivo", "catalogo.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", salida.toByteArray());
        }
    }

    private static String[] fila(String codigo, String sku, String foto,
                                 String web, String falabella, String ripley) {
        return new String[]{codigo, "Armazón " + codigo, "RayBan", sku, "7501234567890",
                null, null, foto, web, falabella, ripley};
    }

    // --- Criterio 1: ZIP con JPG o PNG, sin subcarpetas --------------------

    @Test
    @DisplayName("acepta JPG y PNG")
    void aceptaJpgYPng() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga")
                        .file(hoja(fila("P001", "SKU-1", "P001.jpg", null, null, null),
                                   fila("P002", "SKU-2", "P002.png", null, null, null)))
                        .file(zipDe(new Entrada("P001.jpg", imagen(1200, 1200, "jpg")),
                                    new Entrada("P002.png", imagen(1200, 1200, "png"))))
                        .with(csrf()).session(sesion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fotosAsociadas").value(2));
    }

    @Test
    @DisplayName("rechaza un archivo que no es JPG ni PNG")
    void rechazaOtroFormato() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(hoja(fila("P001", "SKU-1", null, null, null, null)))
                        .file(zipDe(new Entrada("P001.gif", new byte[]{1, 2, 3})))
                        .with(csrf()).session(sesion()))
                .andExpect(jsonPath("$.errores[?(@.mensaje =~ /.*no es JPG ni PNG.*/)]").isNotEmpty());
    }

    @Test
    @DisplayName("rechaza un ZIP con subcarpetas diciendo por qué")
    void rechazaSubcarpetas() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(hoja(fila("P001", "SKU-1", null, null, null, null)))
                        .file(zipDe(new Entrada("fotos/P001.jpg", imagen(1200, 1200, "jpg"))))
                        .with(csrf()).session(sesion()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("subcarpetas")));
    }

    // --- Criterio 3: se rechaza cualquier imagen menor a 1000x1000 ---------

    @Test
    @DisplayName("rechaza una imagen menor a 1000x1000 diciendo cuánto mide")
    void rechazaImagenChica() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(hoja(fila("P001", "SKU-1", "P001.jpg", null, null, null)))
                        .file(zipDe(new Entrada("P001.jpg", imagen(800, 800, "jpg"))))
                        .with(csrf()).session(sesion()))
                .andExpect(jsonPath("$.errores[?(@.mensaje =~ /.*800x800.*/)]").isNotEmpty());
    }

    @Test
    @DisplayName("una imagen chica impide guardar todo el archivo")
    void imagenChicaBloquea() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga")
                        .file(hoja(fila("P001", "SKU-1", "P001.jpg", null, null, null)))
                        .file(zipDe(new Entrada("P001.jpg", imagen(500, 500, "jpg"))))
                        .with(csrf()).session(sesion()))
                .andExpect(status().isConflict());

        assertThat(productoRepository.count()).isZero();
    }

    @Test
    @DisplayName("acepta justo 1000x1000")
    void aceptaElMinimoExacto() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga")
                        .file(hoja(fila("P001", "SKU-1", "P001.jpg", null, null, null)))
                        .file(zipDe(new Entrada("P001.jpg", imagen(1000, 1000, "jpg"))))
                        .with(csrf()).session(sesion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fotosAsociadas").value(1));
    }

    // --- Criterios 2 y 4: asociación por código y las tres versiones -------

    @Test
    @DisplayName("guarda original, 1000 y 400, y las tres se pueden pedir")
    void guardaLasTresVersiones() throws Exception {
        MockHttpSession sesion = sesion();
        mockMvc.perform(multipart("/api/catalogo/carga")
                        .file(hoja(fila("P001", "SKU-1", "P001.jpg", null, null, null)))
                        .file(zipDe(new Entrada("P001.jpg", imagen(1800, 1800, "jpg"))))
                        .with(csrf()).session(sesion))
                .andExpect(status().isOk());

        Producto producto = productoRepository.findByCodigoIgnoreCase("P001").orElseThrow();
        assertThat(producto.getFotoOriginalUrl()).isNotNull();
        assertThat(producto.getFoto1000Url()).isNotNull();
        assertThat(producto.getFoto400Url()).isNotNull();

        // Cada versión sale por HTTP y tiene el tamaño que promete.
        byte[] grande = mockMvc.perform(get(producto.getFoto1000Url()).session(sesion))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        BufferedImage leidaGrande = ImageIO.read(new ByteArrayInputStream(grande));
        assertThat(leidaGrande.getWidth()).isEqualTo(1000);
        assertThat(leidaGrande.getHeight()).isEqualTo(1000);

        byte[] chica = mockMvc.perform(get(producto.getFoto400Url()).session(sesion))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        BufferedImage leidaChica = ImageIO.read(new ByteArrayInputStream(chica));
        assertThat(leidaChica.getWidth()).isEqualTo(400);

        // El original se conserva con su tamaño de origen.
        byte[] original = mockMvc.perform(get(producto.getFotoOriginalUrl()).session(sesion))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(ImageIO.read(new ByteArrayInputStream(original)).getWidth()).isEqualTo(1800);
    }

    @Test
    @DisplayName("una imagen no cuadrada se recorta al centro, no se deforma")
    void recortaEnLugarDeDeformar() throws Exception {
        MockHttpSession sesion = sesion();
        mockMvc.perform(multipart("/api/catalogo/carga")
                        .file(hoja(fila("P001", "SKU-1", "P001.jpg", null, null, null)))
                        .file(zipDe(new Entrada("P001.jpg", imagen(2000, 1200, "jpg"))))
                        .with(csrf()).session(sesion))
                .andExpect(status().isOk());

        Producto producto = productoRepository.findByCodigoIgnoreCase("P001").orElseThrow();
        byte[] grande = mockMvc.perform(get(producto.getFoto1000Url()).session(sesion))
                .andReturn().getResponse().getContentAsByteArray();
        BufferedImage leida = ImageIO.read(new ByteArrayInputStream(grande));
        assertThat(leida.getWidth()).isEqualTo(leida.getHeight());
    }

    @Test
    @DisplayName("una foto cuyo nombre no coincide con el código se rechaza")
    void fotoConNombreQueNoCoincide() throws Exception {
        // Si pasara, la foto se asociaría a nada y nadie se enteraría.
        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(hoja(fila("P001", "SKU-1", "aviator.jpg", null, null, null)))
                        .file(zipDe(new Entrada("aviator.jpg", imagen(1200, 1200, "jpg"))))
                        .with(csrf()).session(sesion()))
                .andExpect(jsonPath("$.errores[?(@.columna == 'foto_archivo')]").isNotEmpty());
    }

    @Test
    @DisplayName("dos imágenes para el mismo código se rechazan")
    void dosImagenesParaUnCodigo() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(hoja(fila("P001", "SKU-1", null, null, null, null)))
                        .file(zipDe(new Entrada("P001.jpg", imagen(1200, 1200, "jpg")),
                                    new Entrada("P001.png", imagen(1200, 1200, "png"))))
                        .with(csrf()).session(sesion()))
                .andExpect(jsonPath("$.errores[?(@.mensaje =~ /.*una sola foto.*/)]").isNotEmpty());
    }

    // --- Criterio 5: todas las variantes comparten la imagen ---------------

    @Test
    @DisplayName("las variantes de un producto comparten su única foto")
    void variantesComparten() throws Exception {
        MockHttpSession sesion = sesion();
        String[] negro = {"P001", "Armazón P001", "RayBan", "SKU-NEG", "750111",
                "color", "negro", "P001.jpg", null, null, null};
        String[] azul = {"P001", "Armazón P001", "RayBan", "SKU-AZU", "750222",
                "color", "azul", "P001.jpg", null, null, null};

        mockMvc.perform(multipart("/api/catalogo/carga")
                        .file(hoja(negro, azul))
                        .file(zipDe(new Entrada("P001.jpg", imagen(1200, 1200, "jpg"))))
                        .with(csrf()).session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skusCreados").value(2))
                .andExpect(jsonPath("$.fotosAsociadas").value(1));

        // La foto vive en el producto, no en cada SKU: la ficha la muestra una
        // vez para las dos variantes.
        Producto producto = productoRepository.findByCodigoIgnoreCase("P001").orElseThrow();
        assertThat(producto.getSkus()).hasSize(2);
        assertThat(producto.getFoto400Url()).isNotNull();

        mockMvc.perform(get("/api/productos/" + producto.getId() + "/detalle").session(sesion))
                .andExpect(jsonPath("$.fotoUrl").value(producto.getFoto400Url()))
                .andExpect(jsonPath("$.skus.length()").value(2));
    }

    // --- Precios por canal desde la plantilla -------------------------------

    @Test
    @DisplayName("los precios de la planilla llegan como publicaciones con precio")
    void preciosPorCanal() throws Exception {
        MockHttpSession sesion = sesion();
        mockMvc.perform(multipart("/api/catalogo/carga")
                        .file(hoja(fila("P001", "SKU-1", null, "189.90", "199.90", "195.00")))
                        .with(csrf()).session(sesion))
                .andExpect(status().isOk());

        assertThat(publicacionRepository.count()).isEqualTo(3);

        Producto producto = productoRepository.findByCodigoIgnoreCase("P001").orElseThrow();
        mockMvc.perform(get("/api/productos/" + producto.getId() + "/detalle").session(sesion))
                .andExpect(jsonPath("$.skus[0].canales[?(@.canal == 'WEB')].precio").value(189.90))
                .andExpect(jsonPath("$.skus[0].canales[?(@.canal == 'FALABELLA')].precio").value(199.90))
                .andExpect(jsonPath("$.skus[0].canales[?(@.canal == 'RIPLEY')].precio").value(195.00));

        // Solo el precio: el tope, la reserva y el código externo son E5, y la
        // cantidad publicada no se guarda nunca (regla 4).
        assertThat(publicacionRepository.findAll()).allSatisfy(publicacion -> {
            assertThat(publicacion.getPrecio()).isNotNull();
            assertThat(publicacion.getSkuExterno()).isNull();
            assertThat(publicacion.getTope()).isNull();
            assertThat(publicacion.getReserva()).isZero();
            assertThat(publicacion.getUltimaCantidadEnviada()).isNull();
        });
    }

    @Test
    @DisplayName("una fila puede traer precio solo en algunos canales")
    void precioParcial() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga")
                        .file(hoja(fila("P001", "SKU-1", null, "189.90", null, null)))
                        .with(csrf()).session(sesion()))
                .andExpect(status().isOk());

        assertThat(publicacionRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("un precio ilegible se rechaza nombrando la fila y la columna")
    void precioIlegible() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(hoja(fila("P001", "SKU-1", null, "ciento noventa", null, null)))
                        .with(csrf()).session(sesion()))
                .andExpect(jsonPath("$.errores[0].columna").value("precio_web"))
                .andExpect(jsonPath("$.errores[0].filas[0]").value(2))
                .andExpect(jsonPath("$.errores[0].mensaje").value(containsString("no es un precio válido")));
    }

    @Test
    @DisplayName("un precio negativo se rechaza")
    void precioNegativo() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(hoja(fila("P001", "SKU-1", null, "-5", null, null)))
                        .with(csrf()).session(sesion()))
                .andExpect(jsonPath("$.errores[?(@.columna == 'precio_web')]").isNotEmpty());
    }

    // --- Servir las imágenes -------------------------------------------------

    @Test
    @DisplayName("una imagen que no existe responde 404")
    void imagenInexistente() throws Exception {
        mockMvc.perform(get("/api/imagenes/productos/nada/400.jpg").session(sesion()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("sin sesión no se sirven las imágenes")
    void imagenSinSesion() throws Exception {
        mockMvc.perform(get("/api/imagenes/productos/p001/400.jpg"))
                .andExpect(status().isUnauthorized());
    }
}
