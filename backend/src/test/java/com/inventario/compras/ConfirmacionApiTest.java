package com.inventario.compras;

import com.inventario.LimpiezaDeDatos;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.Sku;
import com.inventario.movimiento.Movimiento;
import com.inventario.movimiento.MovimientoRepository;
import com.inventario.seguridad.SoporteSeguridadTest;
import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US-12 (confirmar y anular), US-10 (costo promedio ponderado) y US-13
 * (memoria de códigos de proveedor).
 */
@SpringBootTest(properties = "inventario.imagenes.ruta=${java.io.tmpdir}/inventario-confirmacion")
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class ConfirmacionApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private MapeoCodigoProveedorRepository mapeoRepository;
    @Autowired private com.inventario.publicacion.CanalRepository canalRepository;
    @Autowired private com.inventario.publicacion.PublicacionRepository publicacionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private Sku negro;
    private Sku azul;
    private String proveedorId;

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
        negro.setVarianteNombre("color");
        negro.setVarianteValor("negro");
        azul = new Sku();
        azul.setSku("ARM-AVI-AZU");
        azul.setVarianteNombre("color");
        azul.setVarianteValor("azul");
        producto.agregarSku(negro);
        producto.agregarSku(azul);
        productoRepository.save(producto);

        proveedorId = crearProveedor(sesion("operador"));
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

    private String crearProveedor(MockHttpSession sesion) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/proveedores")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razonSocial\":\"Óptica Mayorista SAC\",\"ruc\":\"20512345678\",\"activo\":true}"))
                .andExpect(status().isCreated()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.id");
    }

    private String linea(Sku sku, int cantidad, String costo, String codigo) {
        return """
                {"skuId":%s,"cantidad":%d,"costoUnitario":%s,"codigoProveedor":%s}
                """.formatted(
                sku == null ? "null" : "\"" + sku.getId() + "\"",
                cantidad, costo,
                codigo == null ? "null" : "\"" + codigo + "\"");
    }

    private String crearDocumento(MockHttpSession sesion, String numero, String... lineas) throws Exception {
        String cuerpo = """
                {"proveedorId":"%s","tipoDocumento":"GUIA","numero":"%s",
                 "fechaEmision":"2026-08-20","lineas":[%s]}
                """.formatted(proveedorId, numero, String.join(",", lineas));
        MvcResult r = mockMvc.perform(post("/api/documentos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.id");
    }

    private MvcResult confirmar(MockHttpSession sesion, String documentoId) throws Exception {
        return mockMvc.perform(post("/api/documentos/" + documentoId + "/confirmar")
                .with(csrf()).session(sesion)).andReturn();
    }

    private long stockDe(Sku sku) {
        return movimientoRepository.sumarCantidadPorSku(List.of(sku.getId())).stream()
                .map(fila -> ((Number) fila[1]).longValue()).findFirst().orElse(0L);
    }

    private java.math.BigDecimal costoDe(Sku sku) {
        return movimientoRepository.costoPromedioActualPorSku(List.of(sku.getId())).stream()
                .map(fila -> (java.math.BigDecimal) fila[1]).findFirst().orElse(null);
    }

    // --- US-12: confirmar ---------------------------------------------------

    @Test
    @DisplayName("confirmar genera un movimiento de entrada por cada línea")
    void confirmarGeneraEntradas() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String doc = crearDocumento(sesion, "G001-1",
                linea(negro, 12, "45.50", "AV-NEG"),
                linea(azul, 4, "60.00", "AV-AZU"));

        confirmar(sesion, doc);

        assertThat(movimientoRepository.findAll()).hasSize(2);
        assertThat(stockDe(negro)).isEqualTo(12);
        assertThat(stockDe(azul)).isEqualTo(4);
        assertThat(movimientoRepository.findAll())
                .allMatch(m -> m.getTipo().name().equals("ENTRADA_COMPRA"))
                .allMatch(m -> m.getLineaDoc() != null);
    }

    @Test
    @DisplayName("un borrador no toca el stock hasta que se confirma")
    void borradorNoTocaElStock() throws Exception {
        MockHttpSession sesion = sesion("operador");
        crearDocumento(sesion, "G001-2", linea(negro, 12, "45.50", null));

        assertThat(movimientoRepository.findAll()).isEmpty();
        assertThat(stockDe(negro)).isZero();
    }

    @Test
    @DisplayName("no se confirma un documento sin líneas")
    void sinLineas() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String doc = crearDocumento(sesion, "G001-3");

        mockMvc.perform(post("/api/documentos/" + doc + "/confirmar").with(csrf()).session(sesion))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("no tiene líneas")));

        assertThat(movimientoRepository.findAll()).isEmpty();
    }

    @Test
    @DisplayName("no se confirma con una línea sin SKU, y el mensaje dice cuál")
    void lineaSinSku() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String doc = crearDocumento(sesion, "G001-4",
                linea(negro, 12, "45.50", null),
                linea(null, 4, "60.00", null));

        mockMvc.perform(post("/api/documentos/" + doc + "/confirmar").with(csrf()).session(sesion))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("línea 2")));

        // Ni siquiera la línea que sí tenía SKU entró: o entra el documento
        // entero o no entra nada.
        assertThat(movimientoRepository.findAll()).isEmpty();
    }

    @Test
    @DisplayName("un documento confirmado no se edita")
    void confirmadoNoSeEdita() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String doc = crearDocumento(sesion, "G001-5", linea(negro, 12, "45.50", null));
        confirmar(sesion, doc);

        mockMvc.perform(put("/api/documentos/" + doc)
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"proveedorId":"%s","tipoDocumento":"GUIA","numero":"G001-5",
                                 "fechaEmision":"2026-08-20","lineas":[%s]}
                                """.formatted(proveedorId, linea(negro, 99, "45.50", null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("Anúlalo")));

        assertThat(stockDe(negro)).isEqualTo(12);
    }

    @Test
    @DisplayName("no se confirma dos veces")
    void confirmarDosVeces() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String doc = crearDocumento(sesion, "G001-6", linea(negro, 12, "45.50", null));
        confirmar(sesion, doc);

        mockMvc.perform(post("/api/documentos/" + doc + "/confirmar").with(csrf()).session(sesion))
                .andExpect(status().isConflict());

        assertThat(stockDe(negro)).isEqualTo(12);
    }

    @Test
    @DisplayName("un consultor no confirma")
    void consultorNoConfirma() throws Exception {
        String doc = crearDocumento(sesion("operador"), "G001-7", linea(negro, 12, "45.50", null));

        mockMvc.perform(post("/api/documentos/" + doc + "/confirmar")
                        .with(csrf()).session(sesion("consultor")))
                .andExpect(status().isForbidden());

        assertThat(movimientoRepository.findAll()).isEmpty();
    }

    // --- US-12: anular ------------------------------------------------------

    @Test
    @DisplayName("anular genera los movimientos inversos de todas las líneas")
    void anularGeneraInversos() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String doc = crearDocumento(sesion, "G001-8",
                linea(negro, 12, "45.50", null),
                linea(azul, 4, "60.00", null));
        confirmar(sesion, doc);

        mockMvc.perform(post("/api/documentos/" + doc + "/anular")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"La mercadería volvió al proveedor\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documento.estado").value("ANULADO"));

        // Los originales siguen ahí: se corrige insertando, nunca borrando.
        assertThat(movimientoRepository.findAll()).hasSize(4);
        assertThat(stockDe(negro)).isZero();
        assertThat(stockDe(azul)).isZero();
    }

    @Test
    @DisplayName("no se anula un borrador ni dos veces el mismo documento")
    void anulacionesInvalidas() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String doc = crearDocumento(sesion, "G001-9", linea(negro, 12, "45.50", null));

        mockMvc.perform(post("/api/documentos/" + doc + "/anular")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Error\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("borrador se elimina")));

        confirmar(sesion, doc);
        mockMvc.perform(post("/api/documentos/" + doc + "/anular")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Error\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/documentos/" + doc + "/anular")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Otra vez\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("ya está anulado")));

        assertThat(movimientoRepository.findAll()).hasSize(2);
    }

    // --- US-10: costo promedio ponderado ------------------------------------

    @Test
    @DisplayName("cada ingreso recalcula el costo promedio ponderado")
    void promedioPonderado() throws Exception {
        MockHttpSession sesion = sesion("operador");

        confirmar(sesion, crearDocumento(sesion, "G001-10", linea(negro, 10, "40.00", null)));
        assertThat(costoDe(negro)).isEqualByComparingTo("40.00");

        // 10 a 40 y 10 a 60: el promedio es 50, no 60 ni el del último ingreso.
        confirmar(sesion, crearDocumento(sesion, "G001-11", linea(negro, 10, "60.00", null)));
        assertThat(costoDe(negro)).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("anular la compra devuelve el promedio a lo que era")
    void anularDevuelveElPromedio() throws Exception {
        MockHttpSession sesion = sesion("operador");
        confirmar(sesion, crearDocumento(sesion, "G001-12", linea(negro, 10, "40.00", null)));

        String segundo = crearDocumento(sesion, "G001-13", linea(negro, 10, "60.00", null));
        confirmar(sesion, segundo);
        assertThat(costoDe(negro)).isEqualByComparingTo("50.00");

        mockMvc.perform(post("/api/documentos/" + segundo + "/anular")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Guía equivocada\"}"))
                .andExpect(status().isOk());

        assertThat(costoDe(negro)).isEqualByComparingTo("40.00");
        assertThat(stockDe(negro)).isEqualTo(10);
    }

    @Test
    @DisplayName("la ficha del producto muestra el costo promedio actual")
    void fichaMuestraElCosto() throws Exception {
        MockHttpSession sesion = sesion("operador");
        confirmar(sesion, crearDocumento(sesion, "G001-14", linea(negro, 10, "40.00", null)));

        mockMvc.perform(get("/api/skus?q=ARM-AVI-NEG").session(sesion))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/productos/" + negro.getProducto().getId() + "/detalle").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skus[?(@.sku=='ARM-AVI-NEG')].costoPromedio").value(40.00));
    }

    @Test
    @DisplayName("el historial guarda el costo con el que quedó cada movimiento")
    void historialGuardaLaEvolucion() throws Exception {
        MockHttpSession sesion = sesion("operador");
        confirmar(sesion, crearDocumento(sesion, "G001-15", linea(negro, 10, "40.00", null)));
        confirmar(sesion, crearDocumento(sesion, "G001-16", linea(negro, 10, "60.00", null)));

        mockMvc.perform(get("/api/skus/" + negro.getId() + "/movimientos").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].costoUnitario").value(40.00))
                .andExpect(jsonPath("$[0].costoPromedioResultante").value(40.00))
                .andExpect(jsonPath("$[1].costoUnitario").value(60.00))
                .andExpect(jsonPath("$[1].costoPromedioResultante").value(50.00));
    }

    @Test
    @DisplayName("el conteo inicial exige el costo de lo que se cuenta")
    void conteoExigeCosto() throws Exception {
        MockHttpSession sesion = sesion("operador");

        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidad\":12}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("costo unitario")));

        // Un estante contado vacío no tiene nada que valorizar.
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidad\":0}"))
                .andExpect(status().isCreated());
    }

    // --- US-13: memoria de códigos de proveedor -----------------------------

    @Test
    @DisplayName("asignar un SKU a una línea guarda el código del proveedor")
    void aprendeElCodigo() throws Exception {
        MockHttpSession sesion = sesion("operador");
        crearDocumento(sesion, "G001-17", linea(negro, 10, "40.00", "AV-NEG"));

        mockMvc.perform(get("/api/proveedores/" + proveedorId + "/codigos").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigoProveedor").value("AV-NEG"))
                .andExpect(jsonPath("$[0].sku").value("ARM-AVI-NEG"));
    }

    @Test
    @DisplayName("en un documento posterior el código resuelve el SKU solo")
    void resuelveSolo() throws Exception {
        MockHttpSession sesion = sesion("operador");
        crearDocumento(sesion, "G001-18", linea(negro, 10, "40.00", "AV-NEG"));

        // La segunda guía llega sin SKU, solo con el código del proveedor.
        String segundo = crearDocumento(sesion, "G001-19", linea(null, 5, "42.00", "AV-NEG"));

        mockMvc.perform(get("/api/documentos/" + segundo).session(sesion))
                .andExpect(jsonPath("$.lineas[0].sku").value("ARM-AVI-NEG"))
                .andExpect(jsonPath("$.lineasSinSku").value(0));
    }

    @Test
    @DisplayName("el código resuelve sin importar mayúsculas")
    void resuelveIgnorandoMayusculas() throws Exception {
        MockHttpSession sesion = sesion("operador");
        crearDocumento(sesion, "G001-20", linea(negro, 10, "40.00", "AV-NEG"));
        String segundo = crearDocumento(sesion, "G001-21", linea(null, 5, "42.00", "av-neg"));

        mockMvc.perform(get("/api/documentos/" + segundo).session(sesion))
                .andExpect(jsonPath("$.lineas[0].sku").value("ARM-AVI-NEG"));
    }

    @Test
    @DisplayName("la corrección reemplaza la relación anterior, no agrega otra")
    void laCorreccionReemplaza() throws Exception {
        MockHttpSession sesion = sesion("operador");
        crearDocumento(sesion, "G001-22", linea(negro, 10, "40.00", "AV-100"));

        // El operador corrige: ese código en realidad era el azul.
        crearDocumento(sesion, "G001-23", linea(azul, 5, "60.00", "AV-100"));

        assertThat(mapeoRepository.countByProveedorId(java.util.UUID.fromString(proveedorId))).isEqualTo(1);
        mockMvc.perform(get("/api/proveedores/" + proveedorId + "/codigos").session(sesion))
                .andExpect(jsonPath("$[0].sku").value("ARM-AVI-AZU"));
    }

    @Test
    @DisplayName("las equivalencias se editan y se borran desde su pantalla")
    void pantallaDeEquivalencias() throws Exception {
        MockHttpSession sesion = sesion("operador");

        MvcResult alta = mockMvc.perform(put("/api/proveedores/" + proveedorId + "/codigos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigoProveedor\":\"AV-500\",\"skuId\":\"%s\"}".formatted(negro.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("ARM-AVI-NEG"))
                .andReturn();
        String mapeoId = com.jayway.jsonpath.JsonPath.read(alta.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(java.util.Objects.requireNonNull(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .delete("/api/proveedores/" + proveedorId + "/codigos/" + mapeoId))
                        .with(csrf()).session(sesion))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/proveedores/" + proveedorId + "/codigos").session(sesion))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("un consultor no edita las equivalencias")
    void consultorNoEditaEquivalencias() throws Exception {
        mockMvc.perform(put("/api/proveedores/" + proveedorId + "/codigos")
                        .with(csrf()).session(sesion("consultor")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigoProveedor\":\"AV-500\",\"skuId\":\"%s\"}".formatted(negro.getId())))
                .andExpect(status().isForbidden());
    }

    // --- US-12: la evaluación de publicación (reglas 4 y 5) -----------------

    /** Deja el SKU publicado en un canal activo, con su tope y su reserva. */
    private void publicar(Sku sku, Integer tope, int reserva, Integer ultimaEnviada) {
        com.inventario.publicacion.Canal canal = canalRepository.findAll().getFirst();
        canal.setActivo(true);
        canalRepository.save(canal);

        com.inventario.publicacion.Publicacion publicacion = new com.inventario.publicacion.Publicacion();
        publicacion.setSku(sku);
        publicacion.setCanal(canal);
        publicacion.setSkuExterno("EXT-" + sku.getSku());
        publicacion.setTope(tope);
        publicacion.setReserva(reserva);
        publicacion.setUltimaCantidadEnviada(ultimaEnviada);
        publicacionRepository.save(publicacion);
    }

    @Test
    @DisplayName("confirmar dispara la evaluación y dice qué habría que enviar")
    void confirmarEvaluaLaPublicacion() throws Exception {
        MockHttpSession sesion = sesion("operador");
        publicar(negro, null, 0, 0);
        String doc = crearDocumento(sesion, "G001-24", linea(negro, 12, "45.50", null));

        mockMvc.perform(post("/api/documentos/" + doc + "/confirmar").with(csrf()).session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicacion.length()").value(1))
                .andExpect(jsonPath("$.publicacion[0].cantidadCalculada").value(12))
                .andExpect(jsonPath("$.publicacion[0].cantidadEnviada").value(0))
                .andExpect(jsonPath("$.publicacion[0].skuExterno").value("EXT-ARM-AVI-NEG"));
    }

    @Test
    @DisplayName("regla 4: el tope es un techo, nunca un piso")
    void elTopeEsUnTecho() throws Exception {
        MockHttpSession sesion = sesion("operador");
        publicar(negro, 5, 0, 0);
        String doc = crearDocumento(sesion, "G001-25", linea(negro, 12, "45.50", null));

        // Hay 12 en el estante pero el tope dice 5: se publican 5.
        mockMvc.perform(post("/api/documentos/" + doc + "/confirmar").with(csrf()).session(sesion))
                .andExpect(jsonPath("$.publicacion[0].cantidadCalculada").value(5))
                .andExpect(jsonPath("$.publicacion[0].stock").value(12));
    }

    @Test
    @DisplayName("regla 4: la reserva se descuenta del stock real")
    void laReservaSeDescuenta() throws Exception {
        MockHttpSession sesion = sesion("operador");
        publicar(negro, 100, 4, 0);
        String doc = crearDocumento(sesion, "G001-26", linea(negro, 12, "45.50", null));

        mockMvc.perform(post("/api/documentos/" + doc + "/confirmar").with(csrf()).session(sesion))
                .andExpect(jsonPath("$.publicacion[0].cantidadCalculada").value(8));
    }

    @Test
    @DisplayName("regla 5: si el valor calculado no cambió, no hay nada que enviar")
    void sinCambioNoSeEnviaNada() throws Exception {
        MockHttpSession sesion = sesion("operador");
        // El tope ya está tocado: entren 12 más o no, se siguen publicando 5.
        publicar(negro, 5, 0, 5);
        String doc = crearDocumento(sesion, "G001-27", linea(negro, 12, "45.50", null));

        mockMvc.perform(post("/api/documentos/" + doc + "/confirmar").with(csrf()).session(sesion))
                .andExpect(jsonPath("$.publicacion.length()").value(0));
    }

    @Test
    @DisplayName("anular también vuelve a evaluar la publicación")
    void anularEvaluaLaPublicacion() throws Exception {
        MockHttpSession sesion = sesion("operador");
        publicar(negro, null, 0, 12);
        String doc = crearDocumento(sesion, "G001-28", linea(negro, 12, "45.50", null));
        confirmar(sesion, doc);

        mockMvc.perform(post("/api/documentos/" + doc + "/anular")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Devuelta al proveedor\"}"))
                .andExpect(jsonPath("$.publicacion[0].cantidadCalculada").value(0))
                .andExpect(jsonPath("$.publicacion[0].cantidadEnviada").value(12));
    }

    @Test
    @DisplayName("nada escribe la última cantidad enviada: el envío es US-21")
    void noSeMienteSobreElEnvio() throws Exception {
        MockHttpSession sesion = sesion("operador");
        publicar(negro, null, 0, 0);
        confirmar(sesion, crearDocumento(sesion, "G001-29", linea(negro, 12, "45.50", null)));

        // Marcarla como enviada haría que el sistema dejara de mandar un valor
        // que el canal nunca recibió.
        assertThat(publicacionRepository.findAll().getFirst().getUltimaCantidadEnviada()).isZero();
    }
}
