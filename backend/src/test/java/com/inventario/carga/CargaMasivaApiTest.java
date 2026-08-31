package com.inventario.carga;

import com.inventario.LimpiezaDeDatos;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.Sku;
import com.inventario.catalogo.SkuRepository;
import com.inventario.movimiento.MovimientoRepository;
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
import java.io.ByteArrayOutputStream;
import java.util.List;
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

/** US-01 (carga masiva) y US-02 (validacion del archivo). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class CargaMasivaApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private SkuRepository skuRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private static final String[] ENCABEZADOS = {
            "producto_codigo", "nombre", "marca", "sku", "upc",
            "variante_nombre", "variante_valor", "foto_archivo"};

    @BeforeEach
    void sembrar() {
        limpieza.todo();
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);
    }

    private MockHttpSession sesion(String username) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}"
                                .formatted(username, SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    /** Builds a .xlsx in memory; null cells are left empty, as Excel would. */
    private MockMultipartFile hoja(String[]... filas) throws Exception {
        try (Workbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hojaExcel = libro.createSheet("productos");
            Row encabezado = hojaExcel.createRow(0);
            for (int i = 0; i < ENCABEZADOS.length; i++) {
                encabezado.createCell(i).setCellValue(ENCABEZADOS[i]);
            }
            for (int f = 0; f < filas.length; f++) {
                Row fila = hojaExcel.createRow(f + 1);
                for (int c = 0; c < filas[f].length; c++) {
                    if (filas[f][c] != null) {
                        fila.createCell(c).setCellValue(filas[f][c]);
                    }
                }
            }
            libro.write(salida);
            return new MockMultipartFile("archivo", "catalogo.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    salida.toByteArray());
        }
    }

    /** A real image: the system measures it now, so bytes that are not one fail. */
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

    private MockMultipartFile zip(String... nombres) throws Exception {
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(salida)) {
            for (String nombre : nombres) {
                zip.putNextEntry(new ZipEntry(nombre));
                zip.write(imagen(1200, 1200, nombre.toLowerCase().endsWith(".png") ? "png" : "jpg"));
                zip.closeEntry();
            }
            zip.finish();
            return new MockMultipartFile("imagenes", "fotos.zip", "application/zip", salida.toByteArray());
        }
    }

    private static String[] fila(String codigo, String nombre, String marca, String sku, String upc,
                                 String varianteNombre, String varianteValor, String foto) {
        return new String[]{codigo, nombre, marca, sku, upc, varianteNombre, varianteValor, foto};
    }

    // --- US-01: plantilla y vista previa -----------------------------------

    @Test
    @DisplayName("la plantilla trae los encabezados que su propio lector espera")
    void plantillaTieneLosEncabezados() throws Exception {
        MvcResult descarga = mockMvc.perform(get("/api/catalogo/carga/plantilla").session(sesion("operador")))
                .andExpect(status().isOk())
                .andReturn();

        byte[] bytes = descarga.getResponse().getContentAsByteArray();
        assertThat(bytes).isNotEmpty();

        try (Workbook libro = new XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
            Row encabezado = libro.getSheetAt(0).getRow(0);
            List<String> nombres = new java.util.ArrayList<>();
            for (int i = 0; i < ENCABEZADOS.length; i++) {
                nombres.add(encabezado.getCell(i).getStringCellValue());
            }
            assertThat(nombres).containsExactly(ENCABEZADOS);
            // Los ejemplos van en una segunda hoja, no en la que se rellena: si
            // estuvieran ahi se importarian como productos reales.
            assertThat(libro.getSheetAt(0).getLastRowNum()).isZero();
            assertThat(libro.getNumberOfSheets()).isEqualTo(2);
            assertThat(libro.getSheetAt(1).getLastRowNum()).isEqualTo(3);
        }
    }

    @Test
    @DisplayName("la plantilla vacia se rechaza diciendo que no tiene datos")
    void plantillaVaciaNoSeImporta() throws Exception {
        MvcResult descarga = mockMvc.perform(get("/api/catalogo/carga/plantilla").session(sesion("operador")))
                .andReturn();

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(new MockMultipartFile("archivo", "plantilla.xlsx",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                descarga.getResponse().getContentAsByteArray()))
                        .with(csrf()).session(sesion("operador")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("ninguna fila de datos")));
    }

    @Test
    @DisplayName("la vista previa cuenta productos y SKUs agrupando por producto_codigo")
    void vistaPreviaAgrupa() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI-NEG", "750111", "color", "negro", null),
                fila("P001", "Aviator", "RayBan", "AVI-AZU", "750222", "color", "azul", null),
                fila("P002", "Wayfarer", "Oakley", "WAY", "750333", null, null, null));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(jsonPath("$.totalProductos").value(2))
                .andExpect(jsonPath("$.totalSkus").value(3))
                .andExpect(jsonPath("$.errores.length()").value(0));

        // "Antes de guardar nada": la vista previa no escribe.
        assertThat(productoRepository.count()).isZero();
    }

    @Test
    @DisplayName("un archivo sin las columnas obligatorias se rechaza nombrandolas")
    void faltanColumnas() throws Exception {
        try (Workbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hojaExcel = libro.createSheet("productos");
            Row encabezado = hojaExcel.createRow(0);
            encabezado.createCell(0).setCellValue("producto_codigo");
            hojaExcel.createRow(1).createCell(0).setCellValue("P001");
            libro.write(salida);

            mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                            .file(new MockMultipartFile("archivo", "malo.xlsx",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    salida.toByteArray()))
                            .with(csrf()).session(sesion("operador")))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.mensaje").value(containsString("nombre")))
                    .andExpect(jsonPath("$.mensaje").value(containsString("sku")));
        }
    }

    @Test
    @DisplayName("un archivo que no es xlsx se rechaza con un mensaje util")
    void archivoQueNoEsExcel() throws Exception {
        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(new MockMultipartFile("archivo", "catalogo.xlsx",
                                "application/vnd.ms-excel", "esto no es un excel".getBytes()))
                        .with(csrf()).session(sesion("operador")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString(".xlsx")));
    }

    // --- US-02: validaciones ------------------------------------------------

    @Test
    @DisplayName("SKU repetido: error que nombra las dos filas")
    void skuRepetido() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI", "750111", "color", "negro", null),
                fila("P002", "Wayfarer", "Oakley", "AVI", "750222", null, null, null));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].columna").value("sku"))
                .andExpect(jsonPath("$.errores[0].mensaje").value(containsString("repetido")))
                // Las dos filas, no solo una: buscar la otra a mano es el trabajo
                // que este mensaje tiene que ahorrar.
                .andExpect(jsonPath("$.errores[0].filas").value(org.hamcrest.Matchers.hasItems(2, 3)));
    }

    @Test
    @DisplayName("mismo producto_codigo con nombres distintos: error")
    void nombreIncoherente() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI-NEG", "750111", "color", "negro", null),
                fila("P001", "Aviator Pro", "RayBan", "AVI-AZU", "750222", "color", "azul", null));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(jsonPath("$.errores[?(@.columna == 'nombre')]").isNotEmpty());
    }

    @Test
    @DisplayName("mismo producto_codigo con marcas distintas: error")
    void marcaIncoherente() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI-NEG", "750111", "color", "negro", null),
                fila("P001", "Aviator", "Oakley", "AVI-AZU", "750222", "color", "azul", null));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(jsonPath("$.errores[?(@.columna == 'marca')]").isNotEmpty());
    }

    @Test
    @DisplayName("variante_valor repetida dentro del mismo producto: error")
    void varianteRepetida() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI-NEG", "750111", "color", "negro", null),
                fila("P001", "Aviator", "RayBan", "AVI-N2", "750222", "color", "NEGRO", null));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(jsonPath("$.errores[?(@.columna == 'variante_valor')]").isNotEmpty());
    }

    @Test
    @DisplayName("foto_archivo que no esta en el ZIP: error que nombra la foto")
    void fotoAusenteDelZip() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI", "750111", null, null, "P001.jpg"),
                fila("P002", "Wayfarer", "Oakley", "WAY", "750222", null, null, "P002.jpg"));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(archivo).file(zip("P001.jpg"))
                        .with(csrf()).session(sesion("operador")))
                .andExpect(jsonPath("$.errores[?(@.columna == 'foto_archivo')].mensaje")
                        .value(org.hamcrest.Matchers.hasItem(containsString("P002.jpg"))));
    }

    @Test
    @DisplayName("con el ZIP completo la foto no genera error")
    void fotoPresenteEnZip() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI", "750111", null, null, "P001.jpg"));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa")
                        .file(archivo).file(zip("P001.jpg"))
                        .with(csrf()).session(sesion("operador")))
                .andExpect(jsonPath("$.errores.length()").value(0));
    }

    @Test
    @DisplayName("referenciar una foto sin adjuntar ZIP es error, no silencio")
    void fotoSinZip() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI", "750111", null, null, "P001.jpg"));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(jsonPath("$.errores[?(@.columna == 'foto_archivo')]").isNotEmpty());
    }

    @Test
    @DisplayName("UPC compartido: advertencia NO bloqueante que nombra las filas")
    void upcCompartidoAdvierte() throws Exception {
        // Regla 10: el UPC se repite entre variantes y eso es normal.
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI-NEG", "7501234567890", "color", "negro", null),
                fila("P001", "Aviator", "RayBan", "AVI-AZU", "7501234567890", "color", "azul", null));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(jsonPath("$.errores.length()").value(0))
                .andExpect(jsonPath("$.advertencias.length()").value(1))
                .andExpect(jsonPath("$.advertencias[0].columna").value("upc"))
                .andExpect(jsonPath("$.advertencias[0].filas.length()").value(2));
    }

    @Test
    @DisplayName("una advertencia no impide guardar")
    void advertenciaNoBloquea() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI-NEG", "7501234567890", "color", "negro", null),
                fila("P001", "Aviator", "RayBan", "AVI-AZU", "7501234567890", "color", "azul", null));

        mockMvc.perform(multipart("/api/catalogo/carga").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productosCreados").value(1))
                .andExpect(jsonPath("$.skusCreados").value(2));
    }

    @Test
    @DisplayName("cada error nombra su fila y su columna")
    void erroresNombranFilaYColumna() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", null, "750111", null, null, null));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                // La fila 2 del Excel: encabezado en la 1.
                .andExpect(jsonPath("$.errores[0].filas[0]").value(2))
                .andExpect(jsonPath("$.errores[0].columna").value("sku"));
    }

    @Test
    @DisplayName("un SKU que ya existe en el catalogo se rechaza")
    void skuYaExiste() throws Exception {
        Producto existente = new Producto();
        existente.setCodigo("P999");
        existente.setNombre("Ya estaba");
        Sku sku = new Sku();
        sku.setSku("AVI");
        existente.agregarSku(sku);
        productoRepository.save(existente);

        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI", "750111", null, null, null));

        mockMvc.perform(multipart("/api/catalogo/carga/vista-previa").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(jsonPath("$.errores[?(@.columna == 'sku')].mensaje")
                        .value(org.hamcrest.Matchers.hasItem(containsString("ya existe"))));
    }

    @Test
    @DisplayName("se reportan todos los errores de una vez, no el primero")
    void reportaTodosLosErrores() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", null, "750111", null, null, null),
                fila(null, "Wayfarer", "Oakley", "WAY", "750222", null, null, null));

        MvcResult resultado = mockMvc.perform(multipart("/api/catalogo/carga/vista-previa").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andReturn();

        String cuerpo = resultado.getResponse().getContentAsString();
        assertThat(cuerpo).contains("\"columna\":\"sku\"").contains("\"columna\":\"producto_codigo\"");
    }

    // --- US-01: todo o nada --------------------------------------------------

    @Test
    @DisplayName("con un solo error bloqueante no se guarda ninguna fila")
    void todoONada() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI", "750111", null, null, null),
                fila("P002", "Wayfarer", "Oakley", "WAY", "750222", null, null, null),
                fila("P003", "Lente", "Acuvue", "AVI", "750333", null, null, null));

        mockMvc.perform(multipart("/api/catalogo/carga").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("no se guardó ninguna fila")));

        // Las dos primeras filas eran validas y tampoco quedaron.
        assertThat(productoRepository.count()).isZero();
        assertThat(skuRepository.count()).isZero();
    }

    @Test
    @DisplayName("una carga correcta agrupa por producto_codigo y deja todo con stock cero")
    void cargaCorrecta() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI-NEG", "750111", "color", "negro", null),
                fila("P001", "Aviator", "RayBan", "AVI-AZU", "750222", "color", "azul", null),
                fila("P002", "Wayfarer", "Oakley", "WAY", "750333", null, null, null));

        mockMvc.perform(multipart("/api/catalogo/carga").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productosCreados").value(2))
                .andExpect(jsonPath("$.skusCreados").value(3));

        assertThat(productoRepository.count()).isEqualTo(2);
        assertThat(skuRepository.count()).isEqualTo(3);
        // "Todos los SKUs quedan con stock cero": cero es la ausencia de
        // movimientos, no un movimiento de cero.
        assertThat(movimientoRepository.count()).isZero();

        List<Sku> delAviator = skuRepository.findAll().stream()
                .filter(s -> s.getSku().startsWith("AVI")).toList();
        assertThat(delAviator).hasSize(2);
        assertThat(delAviator.getFirst().getProducto().getId())
                .isEqualTo(delAviator.getLast().getProducto().getId());
    }

    @Test
    @DisplayName("un producto sin variantes queda con variante nula")
    void sinVariantesQuedaNula() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P002", "Wayfarer", "Oakley", "WAY", "750333", null, null, null));

        mockMvc.perform(multipart("/api/catalogo/carga").file(archivo)
                        .with(csrf()).session(sesion("operador")))
                .andExpect(status().isOk());

        assertThat(skuRepository.findAll().getFirst().getVarianteValor()).isNull();
    }

    // --- Permisos ------------------------------------------------------------

    @Test
    @DisplayName("el consultor no puede importar el catalogo")
    void consultorNoImporta() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI", "750111", null, null, null));

        mockMvc.perform(multipart("/api/catalogo/carga").file(archivo)
                        .with(csrf()).session(sesion("consultor")))
                .andExpect(status().isForbidden());

        assertThat(productoRepository.count()).isZero();
    }

    @Test
    @DisplayName("sin sesion no se importa nada")
    void sinSesion() throws Exception {
        MockMultipartFile archivo = hoja(
                fila("P001", "Aviator", "RayBan", "AVI", "750111", null, null, null));

        mockMvc.perform(multipart("/api/catalogo/carga").file(archivo).with(csrf()))
                .andExpect(status().isUnauthorized());
    }
}
