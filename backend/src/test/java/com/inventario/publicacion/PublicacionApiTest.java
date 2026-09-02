package com.inventario.publicacion;

import com.inventario.LimpiezaDeDatos;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.Sku;
import com.inventario.seguridad.SoporteSeguridadTest;
import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.UsuarioRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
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

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-20 (topes y reserva) y US-23 (códigos externos). */
@SpringBootTest(properties = "inventario.imagenes.ruta=${java.io.tmpdir}/inventario-publicacion")
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class PublicacionApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private CanalRepository canalRepository;
    @Autowired private PublicacionRepository publicacionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private Sku negro;
    private Sku azul;
    private Sku carey;
    private String canalWeb;

    /** Regla 10: el UPC se repite entre variantes a propósito. */
    private static final String UPC_COMPARTIDO = "7501234567890";
    private static final String UPC_PROPIO = "7501234567891";

    @BeforeEach
    void sembrar() throws Exception {
        limpieza.todo();
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);

        Producto producto = new Producto();
        producto.setCodigo("P001");
        producto.setNombre("Armazón Aviator");
        negro = new Sku();
        negro.setSku("ARM-AVI-NEG");
        negro.setUpc(UPC_COMPARTIDO);
        negro.setVarianteNombre("color");
        negro.setVarianteValor("negro");
        azul = new Sku();
        azul.setSku("ARM-AVI-AZU");
        azul.setUpc(UPC_COMPARTIDO);
        azul.setVarianteNombre("color");
        azul.setVarianteValor("azul");
        carey = new Sku();
        carey.setSku("ARM-AVI-CAR");
        carey.setUpc(UPC_PROPIO);
        carey.setVarianteNombre("color");
        carey.setVarianteValor("carey");
        producto.agregarSku(negro);
        producto.agregarSku(azul);
        producto.agregarSku(carey);
        productoRepository.save(producto);

        canalWeb = canalRepository.findAll().stream()
                .filter(c -> c.getCodigo().equals("WEB")).findFirst().orElseThrow()
                .getId().toString();

        contar(sesion("operador"), negro, 12);
    }

    // --- ayudas -------------------------------------------------------------

    private MockHttpSession sesion(String username) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}"
                                .formatted(username, SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    private void contar(MockHttpSession sesion, Sku sku, int cantidad) throws Exception {
        mockMvc.perform(post("/api/skus/" + sku.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidad\":%d,\"costoUnitario\":40.00}".formatted(cantidad)))
                .andExpect(status().isCreated());
    }

    private void guardar(MockHttpSession sesion, Sku sku, String cuerpo) throws Exception {
        mockMvc.perform(put("/api/skus/" + sku.getId() + "/publicaciones/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isOk());
    }

    /** Un .xlsx como el que exporta la plataforma, ya reducido a dos columnas. */
    private MockMultipartFile archivoDeCodigos(String[][] filas) throws Exception {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("codigos");
            Row encabezado = hoja.createRow(0);
            encabezado.createCell(0).setCellValue("codigo_externo");
            encabezado.createCell(1).setCellValue("upc");
            for (int i = 0; i < filas.length; i++) {
                Row fila = hoja.createRow(i + 1);
                if (filas[i][0] != null) {
                    fila.createCell(0).setCellValue(filas[i][0]);
                }
                if (filas[i][1] != null) {
                    fila.createCell(1).setCellValue(filas[i][1]);
                }
            }
            libro.write(salida);
            return new MockMultipartFile("archivo", "codigos.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    salida.toByteArray());
        }
    }

    // --- US-20: topes y reserva ---------------------------------------------

    @Test
    @DisplayName("cada SKU tiene un tope independiente por canal")
    void topePorCanal() throws Exception {
        MockHttpSession sesion = sesion("operador");
        guardar(sesion, negro, "{\"tope\":5}");

        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(status().isOk())
                // Los tres canales, con o sin fila todavía.
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].tope").value(5))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].cantidadPublicada").value(5))
                // Los otros dos siguen sin tope propio.
                .andExpect(jsonPath("$[?(@.canalCodigo=='FALABELLA')].tope").value(
                        org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.nullValue())));
    }

    @Test
    @DisplayName("el tope por defecto del canal se aplica a los SKUs sin tope propio")
    void topePorDefecto() throws Exception {
        MockHttpSession sesion = sesion("operador");

        mockMvc.perform(put("/api/canales/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topePorDefecto\":4,\"comisionPorcentaje\":12.50,\"activo\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topePorDefecto").value(4));

        // El SKU no tiene tope propio: hereda el 4 del canal.
        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].topeEfectivo").value(4))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].cantidadPublicada").value(4));

        // Con tope propio, el propio manda.
        guardar(sesion, negro, "{\"tope\":9}");
        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].topeEfectivo").value(9))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].cantidadPublicada").value(9));
    }

    @Test
    @DisplayName("la reserva se descuenta y su valor por defecto es cero")
    void reserva() throws Exception {
        MockHttpSession sesion = sesion("operador");

        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].reserva").value(0))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].cantidadPublicada").value(12));

        guardar(sesion, negro, "{\"reserva\":4}");

        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].reserva").value(4))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].cantidadPublicada").value(8));
    }

    @Test
    @DisplayName("la cantidad publicada nunca supera el stock real")
    void nuncaMasQueElStock() throws Exception {
        MockHttpSession sesion = sesion("operador");
        // Tope 100 con 12 en el estante: se publican 12, no 100. Regla 4.
        guardar(sesion, negro, "{\"tope\":100}");

        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].cantidadPublicada").value(12));
    }

    @Test
    @DisplayName("un consultor lee la configuración pero no la cambia")
    void consultorNoConfigura() throws Exception {
        mockMvc.perform(get("/api/canales").session(sesion("consultor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(put("/api/canales/" + canalWeb)
                        .with(csrf()).session(sesion("consultor")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topePorDefecto\":4,\"comisionPorcentaje\":10.00,\"activo\":true}"))
                .andExpect(status().isForbidden());
    }

    // --- US-23: códigos externos --------------------------------------------

    @Test
    @DisplayName("un SKU sin código externo queda señalado como no sincronizable")
    void sinCodigoNoSeSincroniza() throws Exception {
        MockHttpSession sesion = sesion("operador");

        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].sincronizable").value(false));

        guardar(sesion, negro, "{\"skuExterno\":\"WEB-001\"}");

        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].sincronizable").value(true));
    }

    @Test
    @DisplayName("dentro de un canal un código externo apunta a un solo SKU")
    void codigoUnicoPorCanal() throws Exception {
        MockHttpSession sesion = sesion("operador");
        guardar(sesion, negro, "{\"skuExterno\":\"WEB-001\"}");

        mockMvc.perform(put("/api/skus/" + azul.getId() + "/publicaciones/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skuExterno\":\"WEB-001\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("ARM-AVI-NEG")));
    }

    @Test
    @DisplayName("importar cruza por UPC y asigna las coincidencias únicas")
    void importaLasUnicas() throws Exception {
        MockHttpSession sesion = sesion("operador");

        mockMvc.perform(multipart("/api/canales/" + canalWeb + "/publicaciones/importar")
                        .file(archivoDeCodigos(new String[][] {{"WEB-CAR", UPC_PROPIO}}))
                        .with(csrf()).session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asignados").value(1))
                .andExpect(jsonPath("$.ambiguos.length()").value(0))
                .andExpect(jsonPath("$.sinPareja.length()").value(0));

        // Se comprueba por la API y no por el repositorio: el sku es lazy y
        // leerlo fuera de la transacción explota, que es justo lo que
        // open-in-view apagado tiene que garantizar.
        mockMvc.perform(get("/api/canales/" + canalWeb + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sku").value("ARM-AVI-CAR"))
                .andExpect(jsonPath("$[0].skuExterno").value("WEB-CAR"))
                .andExpect(jsonPath("$[0].sincronizable").value(true));
    }

    @Test
    @DisplayName("un UPC compartido entre variantes no se asigna solo: queda ambiguo")
    void upcCompartidoQuedaAmbiguo() throws Exception {
        MockHttpSession sesion = sesion("operador");

        // Regla 10: elegir una al azar dejaría el código en el armazón
        // equivocado y nadie se enteraría hasta vender el que no era.
        mockMvc.perform(multipart("/api/canales/" + canalWeb + "/publicaciones/importar")
                        .file(archivoDeCodigos(new String[][] {{"WEB-AVI", UPC_COMPARTIDO}}))
                        .with(csrf()).session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asignados").value(0))
                .andExpect(jsonPath("$.ambiguos.length()").value(1))
                .andExpect(jsonPath("$.ambiguos[0].codigoExterno").value("WEB-AVI"))
                .andExpect(jsonPath("$.ambiguos[0].skus.length()").value(2));

        assertThat(publicacionRepository.findAll()).noneMatch(p -> "WEB-AVI".equals(p.getSkuExterno()));
    }

    @Test
    @DisplayName("el cruce reporta los códigos que quedaron sin pareja")
    void reportaLosSinPareja() throws Exception {
        MockHttpSession sesion = sesion("operador");

        mockMvc.perform(multipart("/api/canales/" + canalWeb + "/publicaciones/importar")
                        .file(archivoDeCodigos(new String[][] {
                                {"WEB-CAR", UPC_PROPIO},
                                {"WEB-XXX", "0000000000000"},
                                {"WEB-SIN", null}}))
                        .with(csrf()).session(sesion))
                .andExpect(jsonPath("$.asignados").value(1))
                .andExpect(jsonPath("$.sinPareja.length()").value(2))
                .andExpect(jsonPath("$.sinPareja[0].codigoExterno").value("WEB-XXX"))
                .andExpect(jsonPath("$.sinPareja[0].fila").value(3));
    }

    @Test
    @DisplayName("un archivo sin las columnas esperadas lo dice y no importa nada")
    void archivoSinColumnas() throws Exception {
        MockHttpSession sesion = sesion("operador");
        MockMultipartFile malo;
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("x");
            hoja.createRow(0).createCell(0).setCellValue("otra_cosa");
            libro.write(salida);
            malo = new MockMultipartFile("archivo", "malo.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    salida.toByteArray());
        }

        mockMvc.perform(multipart("/api/canales/" + canalWeb + "/publicaciones/importar")
                        .file(malo).with(csrf()).session(sesion))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("codigo_externo")));
    }

    @Test
    @DisplayName("el listado del canal filtra los que no tienen código")
    void filtraLosSinCodigo() throws Exception {
        MockHttpSession sesion = sesion("operador");
        guardar(sesion, negro, "{\"skuExterno\":\"WEB-001\"}");
        mockMvc.perform(put("/api/skus/" + azul.getId() + "/publicaciones/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tope\":3}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/canales/" + canalWeb + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/canales/" + canalWeb + "/publicaciones?sinCodigo=true").session(sesion))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sku").value("ARM-AVI-AZU"));
    }

    @Test
    @DisplayName("el resumen del canal cuenta los publicados y los que faltan")
    void resumenDelCanal() throws Exception {
        MockHttpSession sesion = sesion("operador");
        guardar(sesion, negro, "{\"skuExterno\":\"WEB-001\"}");
        mockMvc.perform(put("/api/skus/" + azul.getId() + "/publicaciones/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tope\":3}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/canales").session(sesion))
                .andExpect(jsonPath("$[?(@.codigo=='WEB')].skusPublicados").value(2))
                .andExpect(jsonPath("$[?(@.codigo=='WEB')].skusSinCodigo").value(1));
    }

    @Test
    @DisplayName("un consultor no importa códigos")
    void consultorNoImporta() throws Exception {
        mockMvc.perform(multipart("/api/canales/" + canalWeb + "/publicaciones/importar")
                        .file(archivoDeCodigos(new String[][] {{"WEB-CAR", UPC_PROPIO}}))
                        .with(csrf()).session(sesion("consultor")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("la evaluación de publicación usa el mismo número que la pantalla")
    void laPantallaYLaEvaluacionCoinciden() throws Exception {
        MockHttpSession sesion = sesion("operador");
        mockMvc.perform(put("/api/canales/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topePorDefecto\":8,\"comisionPorcentaje\":0.00,\"activo\":true}"))
                .andExpect(status().isOk());
        guardar(sesion, negro, "{\"reserva\":2,\"skuExterno\":\"WEB-001\"}");

        // La pantalla dice min(8, 12-2) = 8.
        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].cantidadPublicada").value(8));

        // Y la evaluación que dispara una salida dice lo mismo.
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/salida")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SALIDA_MERMA\",\"cantidad\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.publicacion[0].cantidadCalculada").value(8));
    }

    // --- US-24: edición rápida de los tres canales ---------------------------

    @Test
    @DisplayName("guarda precio y cantidad de varios canales de una vez")
    void edicionRapida() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String falabella = canalRepository.findAll().stream()
                .filter(c -> c.getCodigo().equals("FALABELLA")).findFirst().orElseThrow()
                .getId().toString();

        mockMvc.perform(put("/api/skus/" + negro.getId() + "/publicaciones")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canales":[
                                  {"canalId":"%s","cantidad":5,"precio":120.00},
                                  {"canalId":"%s","cantidad":3,"precio":135.00}],
                                 "confirmaSobreStock":false}
                                """.formatted(canalWeb, falabella)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canales.length()").value(2))
                // "Editar la cantidad de un canal actualiza el tope de ese canal".
                .andExpect(jsonPath("$.canales[0].tope").value(5))
                .andExpect(jsonPath("$.canales[0].cantidadPublicada").value(5))
                .andExpect(jsonPath("$.canales[1].tope").value(3));
    }

    @Test
    @DisplayName("solo viajan los canales tocados: el tercero queda como estaba")
    void soloLosTocados() throws Exception {
        MockHttpSession sesion = sesion("operador");
        guardar(sesion, negro, "{\"tope\":9,\"precio\":99.00}");

        String falabella = canalRepository.findAll().stream()
                .filter(c -> c.getCodigo().equals("FALABELLA")).findFirst().orElseThrow()
                .getId().toString();

        mockMvc.perform(put("/api/skus/" + negro.getId() + "/publicaciones")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canales":[{"canalId":"%s","cantidad":4,"precio":150.00}],
                                 "confirmaSobreStock":false}
                                """.formatted(falabella)))
                .andExpect(status().isOk());

        // Web no se tocó: conserva su tope y su precio.
        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].tope").value(9))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].precio").value(99.00));
    }

    @Test
    @DisplayName("publicar más que el stock exige confirmación explícita")
    void sobreStockExigeConfirmacion() throws Exception {
        MockHttpSession sesion = sesion("operador");

        // Regla 4: nunca se publica más que el stock real sin confirmación.
        mockMvc.perform(put("/api/skus/" + negro.getId() + "/publicaciones")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canales":[{"canalId":"%s","cantidad":20,"precio":120.00}],
                                 "confirmaSobreStock":false}
                                """.formatted(canalWeb)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("solo hay 12")));

        // Nada se guardó.
        mockMvc.perform(get("/api/skus/" + negro.getId() + "/publicaciones").session(sesion))
                .andExpect(jsonPath("$[?(@.canalCodigo=='WEB')].tope").value(
                        org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.nullValue())));
    }

    @Test
    @DisplayName("con la confirmación se guarda, pero se sigue publicando el stock")
    void conConfirmacionSeGuarda() throws Exception {
        MockHttpSession sesion = sesion("operador");

        mockMvc.perform(put("/api/skus/" + negro.getId() + "/publicaciones")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canales":[{"canalId":"%s","cantidad":20,"precio":120.00}],
                                 "confirmaSobreStock":true}
                                """.formatted(canalWeb)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canales[0].tope").value(20))
                // El tope es un techo y no un piso: la plataforma ve 12.
                .andExpect(jsonPath("$.canales[0].cantidadPublicada").value(12));
    }

    @Test
    @DisplayName("un consultor no edita precios ni cantidades")
    void consultorNoEditaPrecios() throws Exception {
        mockMvc.perform(put("/api/skus/" + negro.getId() + "/publicaciones")
                        .with(csrf()).session(sesion("consultor")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"canales":[{"canalId":"%s","cantidad":1,"precio":10.00}],
                                 "confirmaSobreStock":false}
                                """.formatted(canalWeb)))
                .andExpect(status().isForbidden());
    }

    // --- US-25: margen real por canal ----------------------------------------

    @Test
    @DisplayName("la ficha del producto muestra precio, comisión, costo y margen")
    void laFichaMuestraElMargen() throws Exception {
        MockHttpSession sesion = sesion("operador");
        mockMvc.perform(put("/api/canales/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topePorDefecto\":null,\"comisionPorcentaje\":12.50,\"activo\":true}"))
                .andExpect(status().isOk());
        guardar(sesion, negro, "{\"precio\":100.00}");

        // El costo promedio del SKU es 40.00: se contó a ese costo.
        mockMvc.perform(get("/api/productos/" + negro.getProducto().getId() + "/detalle").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skus[?(@.sku=='ARM-AVI-NEG')].canales[?(@.canal=='WEB')].precio")
                        .value(100.00))
                .andExpect(jsonPath("$.skus[?(@.sku=='ARM-AVI-NEG')].canales[?(@.canal=='WEB')].comision")
                        .value(12.50))
                .andExpect(jsonPath("$.skus[?(@.sku=='ARM-AVI-NEG')].canales[?(@.canal=='WEB')].costoPromedio")
                        .value(40.00))
                // 100 - 12.50 - 40 = 47.50
                .andExpect(jsonPath("$.skus[?(@.sku=='ARM-AVI-NEG')].canales[?(@.canal=='WEB')].margen")
                        .value(47.50));
    }

    @Test
    @DisplayName("el reporte ordena por margen y deja al final los que no tienen")
    void reporteDeMargenes() throws Exception {
        MockHttpSession sesion = sesion("operador");
        mockMvc.perform(put("/api/canales/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topePorDefecto\":null,\"comisionPorcentaje\":0.00,\"activo\":true}"))
                .andExpect(status().isOk());

        contar(sesion, azul, 5);
        guardar(sesion, negro, "{\"precio\":100.00}");
        mockMvc.perform(put("/api/skus/" + azul.getId() + "/publicaciones/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"precio\":200.00}"))
                .andExpect(status().isOk());
        // Este queda sin precio: no tiene margen, que no es margen cero.
        mockMvc.perform(put("/api/skus/" + carey.getId() + "/publicaciones/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tope\":3}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/margenes?canalId=" + canalWeb).session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                // 200-40=160 primero, después 100-40=60, y el sin precio al final.
                .andExpect(jsonPath("$[0].sku").value("ARM-AVI-AZU"))
                .andExpect(jsonPath("$[0].margen").value(160.00))
                .andExpect(jsonPath("$[1].sku").value("ARM-AVI-NEG"))
                .andExpect(jsonPath("$[1].margen").value(60.00))
                .andExpect(jsonPath("$[2].sku").value("ARM-AVI-CAR"))
                .andExpect(jsonPath("$[2].margen").doesNotExist());
    }

    @Test
    @DisplayName("un margen negativo se calcula y se devuelve, no se esconde")
    void margenNegativo() throws Exception {
        MockHttpSession sesion = sesion("operador");
        mockMvc.perform(put("/api/canales/" + canalWeb)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topePorDefecto\":null,\"comisionPorcentaje\":15.00,\"activo\":true}"))
                .andExpect(status().isOk());
        // Vender a 40 lo que costó 40, pagando 15% de comisión, es perder.
        guardar(sesion, negro, "{\"precio\":40.00}");

        mockMvc.perform(get("/api/margenes?canalId=" + canalWeb).session(sesion))
                .andExpect(jsonPath("$[0].margen").value(-6.00));
    }

    @Test
    @DisplayName("un consultor sí lee el reporte de márgenes: US-25 es de ese rol")
    void consultorLeeMargenes() throws Exception {
        mockMvc.perform(get("/api/margenes").session(sesion("consultor")))
                .andExpect(status().isOk());
    }
}
