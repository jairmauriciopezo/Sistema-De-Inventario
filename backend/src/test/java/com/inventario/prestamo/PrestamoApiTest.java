package com.inventario.prestamo;

import com.inventario.LimpiezaDeDatos;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.Sku;
import com.inventario.movimiento.Movimiento;
import com.inventario.movimiento.MovimientoRepository;
import com.inventario.movimiento.TipoMovimiento;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-17 (registrar), US-18 (cerrar) y US-19 (estado de cuenta). */
@SpringBootTest(properties = "inventario.imagenes.ruta=${java.io.tmpdir}/inventario-prestamos")
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class PrestamoApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private PrestamoRepository prestamoRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private Sku negro;
    private Sku azul;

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

        contar(sesion("operador"), negro, 10);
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

    private String prestar(MockHttpSession sesion, int cantidad) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/prestamos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"terceroNuevo":{"nombre":"Óptica del Centro","documentoIdentidad":"12345678"},
                                 "skuId":"%s","cantidad":%d}
                                """.formatted(negro.getId(), cantidad)))
                .andExpect(status().isCreated()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.prestamo.id");
    }

    private MvcResult cerrar(MockHttpSession sesion, String prestamoId, String cuerpo) throws Exception {
        return mockMvc.perform(post("/api/prestamos/" + prestamoId + "/cierres")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andReturn();
    }

    private long stockDe(Sku sku) {
        return movimientoRepository.sumarCantidadPorSku(List.of(sku.getId())).stream()
                .map(fila -> ((Number) fila[1]).longValue()).findFirst().orElse(0L);
    }

    private long contarDeTipo(TipoMovimiento tipo) {
        return movimientoRepository.findAll().stream().filter(m -> m.getTipo() == tipo).count();
    }

    // --- US-17: registrar un préstamo ---------------------------------------

    @Test
    @DisplayName("el préstamo descuenta el stock y queda pendiente")
    void registraYDescuenta() throws Exception {
        MockHttpSession sesion = sesion("operador");

        mockMvc.perform(post("/api/prestamos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"terceroNuevo":{"nombre":"Óptica del Centro"},
                                 "skuId":"%s","cantidad":3}
                                """.formatted(negro.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.prestamo.cantidad").value(3))
                .andExpect(jsonPath("$.prestamo.pendiente").value(3))
                .andExpect(jsonPath("$.prestamo.tercero").value("Óptica del Centro"));

        assertThat(stockDe(negro)).isEqualTo(7);
        assertThat(contarDeTipo(TipoMovimiento.SALIDA_PRESTAMO)).isEqualTo(1);
    }

    @Test
    @DisplayName("se puede crear el tercero desde la misma pantalla, o elegir uno")
    void terceroNuevoOExistente() throws Exception {
        MockHttpSession sesion = sesion("operador");
        prestar(sesion, 1);

        MvcResult lista = mockMvc.perform(get("/api/terceros").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn();
        String terceroId = com.jayway.jsonpath.JsonPath.read(
                lista.getResponse().getContentAsString(), "$[0].id");

        mockMvc.perform(post("/api/prestamos")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"terceroId\":\"%s\",\"skuId\":\"%s\",\"cantidad\":2}"
                                .formatted(terceroId, negro.getId())))
                .andExpect(status().isCreated());

        // El segundo préstamo no duplicó al tercero.
        mockMvc.perform(get("/api/terceros").session(sesion))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("hay que elegir un tercero o crear uno, no las dos cosas ni ninguna")
    void terceroObligatorio() throws Exception {
        mockMvc.perform(post("/api/prestamos")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skuId\":\"%s\",\"cantidad\":1}".formatted(negro.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("tercero")));

        assertThat(stockDe(negro)).isEqualTo(10);
    }

    @Test
    @DisplayName("no se presta más de lo que hay")
    void noMasQueElStock() throws Exception {
        mockMvc.perform(post("/api/prestamos")
                        .with(csrf()).session(sesion("operador")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"terceroNuevo":{"nombre":"Óptica del Centro"},
                                 "skuId":"%s","cantidad":11}
                                """.formatted(negro.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("quedan 10")));

        assertThat(stockDe(negro)).isEqualTo(10);
        assertThat(prestamoRepository.findAll()).isEmpty();
    }

    @Test
    @DisplayName("el listado de pendientes trae los días transcurridos")
    void pendientesConDias() throws Exception {
        MockHttpSession sesion = sesion("operador");
        prestar(sesion, 3);

        mockMvc.perform(get("/api/prestamos").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].pendiente").value(3))
                .andExpect(jsonPath("$[0].diasTranscurridos").value(0));
    }

    @Test
    @DisplayName("un consultor no presta")
    void consultorNoPresta() throws Exception {
        mockMvc.perform(post("/api/prestamos")
                        .with(csrf()).session(sesion("consultor")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"terceroNuevo":{"nombre":"X"},"skuId":"%s","cantidad":1}
                                """.formatted(negro.getId())))
                .andExpect(status().isForbidden());
    }

    // --- US-18: cerrar el préstamo ------------------------------------------

    @Test
    @DisplayName("devolución del mismo producto como vendible: el stock vuelve")
    void devolucionVendible() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String prestamo = prestar(sesion, 3);
        assertThat(stockDe(negro)).isEqualTo(7);

        cerrar(sesion, prestamo, "{\"tipoCierre\":\"DEVOLUCION_MISMO\",\"cantidad\":3,\"destino\":\"VENDIBLE\"}");

        assertThat(stockDe(negro)).isEqualTo(10);
        assertThat(contarDeTipo(TipoMovimiento.ENTRADA_DEVOLUCION_PRESTAMO)).isEqualTo(1);
    }

    @Test
    @DisplayName("devolución como merma: entra y sale, para que la merma se vea")
    void devolucionMerma() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String prestamo = prestar(sesion, 3);

        cerrar(sesion, prestamo, "{\"tipoCierre\":\"DEVOLUCION_MISMO\",\"cantidad\":3,\"destino\":\"MERMA\"}");

        // El stock no sube: volvió rota. Pero queda registrada como merma y no
        // como un préstamo que se esfumó.
        assertThat(stockDe(negro)).isEqualTo(7);
        assertThat(contarDeTipo(TipoMovimiento.ENTRADA_DEVOLUCION_PRESTAMO)).isEqualTo(1);
        assertThat(contarDeTipo(TipoMovimiento.SALIDA_MERMA)).isEqualTo(1);
    }

    @Test
    @DisplayName("entrega de otro producto: entra el recibido con su costo")
    void entregaOtro() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String prestamo = prestar(sesion, 3);

        cerrar(sesion, prestamo, """
                {"tipoCierre":"ENTREGA_OTRO","cantidad":3,
                 "skuRecibidoId":"%s","costoRecibido":55.00}
                """.formatted(azul.getId()));

        // Lo prestado no vuelve; entra lo otro con su propio costo.
        assertThat(stockDe(negro)).isEqualTo(7);
        assertThat(stockDe(azul)).isEqualTo(3);

        Movimiento entrada = movimientoRepository.findAll().stream()
                .filter(m -> m.getTipo() == TipoMovimiento.ENTRADA_DEVOLUCION_PRESTAMO)
                .findFirst().orElseThrow();
        assertThat(entrada.getCostoUnitario()).isEqualByComparingTo("55.00");
    }

    @Test
    @DisplayName("pago en efectivo: se escribe la reclasificación, no se edita el movimiento")
    void pagoEnEfectivo() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String prestamo = prestar(sesion, 3);

        cerrar(sesion, prestamo, "{\"tipoCierre\":\"PAGO_EFECTIVO\",\"cantidad\":3,\"montoPagado\":250.00}");

        // La mercadería ya no estaba y no vuelve: el stock neto no se mueve.
        assertThat(stockDe(negro)).isEqualTo(7);

        // La regla 2 no deja reclasificar el movimiento original, así que la
        // reclasificación se escribe: vuelve del préstamo y sale vendida.
        assertThat(contarDeTipo(TipoMovimiento.SALIDA_PRESTAMO)).isEqualTo(1);
        assertThat(contarDeTipo(TipoMovimiento.ENTRADA_DEVOLUCION_PRESTAMO)).isEqualTo(1);
        assertThat(contarDeTipo(TipoMovimiento.SALIDA_VENTA_PRESENCIAL)).isEqualTo(1);

        Movimiento venta = movimientoRepository.findAll().stream()
                .filter(m -> m.getTipo() == TipoMovimiento.SALIDA_VENTA_PRESENCIAL)
                .findFirst().orElseThrow();
        assertThat(venta.getCanalOrigen().name()).isEqualTo("PRESENCIAL");
    }

    @Test
    @DisplayName("un reporte por motivo ve la venta, no un préstamo sin cobrar")
    void elReporteVeLaVenta() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String prestamo = prestar(sesion, 3);
        cerrar(sesion, prestamo, "{\"tipoCierre\":\"PAGO_EFECTIVO\",\"cantidad\":3,\"montoPagado\":250.00}");

        mockMvc.perform(get("/api/movimientos?tipo=SALIDA_VENTA_PRESENCIAL").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].cantidad").value(-3));
    }

    @Test
    @DisplayName("el cierre parcial deja el resto pendiente")
    void cierreParcial() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String prestamo = prestar(sesion, 5);

        cerrar(sesion, prestamo, "{\"tipoCierre\":\"DEVOLUCION_MISMO\",\"cantidad\":2,\"destino\":\"VENDIBLE\"}");

        mockMvc.perform(get("/api/prestamos/" + prestamo).session(sesion))
                .andExpect(jsonPath("$.pendiente").value(3));

        // Sigue en el listado de pendientes.
        mockMvc.perform(get("/api/prestamos").session(sesion))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("un préstamo cerrado deja de aparecer en pendientes")
    void cerradoDesaparece() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String prestamo = prestar(sesion, 3);
        cerrar(sesion, prestamo, "{\"tipoCierre\":\"DEVOLUCION_MISMO\",\"cantidad\":3,\"destino\":\"VENDIBLE\"}");

        mockMvc.perform(get("/api/prestamos").session(sesion))
                .andExpect(jsonPath("$.length()").value(0));

        // Pero sigue existiendo: pedir todos lo trae.
        mockMvc.perform(get("/api/prestamos?pendientes=false").session(sesion))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].pendiente").value(0));
    }

    @Test
    @DisplayName("no se cierra más de lo que queda pendiente")
    void noMasQueLoPendiente() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String prestamo = prestar(sesion, 3);

        mockMvc.perform(post("/api/prestamos/" + prestamo + "/cierres")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoCierre\":\"DEVOLUCION_MISMO\",\"cantidad\":4,\"destino\":\"VENDIBLE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("Solo quedan 3")));

        assertThat(stockDe(negro)).isEqualTo(7);
    }

    @Test
    @DisplayName("no se cierra dos veces el mismo préstamo")
    void noSeCierraDosVeces() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String prestamo = prestar(sesion, 3);
        cerrar(sesion, prestamo, "{\"tipoCierre\":\"DEVOLUCION_MISMO\",\"cantidad\":3,\"destino\":\"VENDIBLE\"}");

        mockMvc.perform(post("/api/prestamos/" + prestamo + "/cierres")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoCierre\":\"PAGO_EFECTIVO\",\"cantidad\":1,\"montoPagado\":50.00}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("ya está cerrado")));
    }

    @Test
    @DisplayName("cada rama exige sus propios campos")
    void camposPorRama() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String prestamo = prestar(sesion, 3);

        mockMvc.perform(post("/api/prestamos/" + prestamo + "/cierres")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoCierre\":\"DEVOLUCION_MISMO\",\"cantidad\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("vendible o como merma")));

        mockMvc.perform(post("/api/prestamos/" + prestamo + "/cierres")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoCierre\":\"PAGO_EFECTIVO\",\"cantidad\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("monto")));

        mockMvc.perform(post("/api/prestamos/" + prestamo + "/cierres")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoCierre\":\"ENTREGA_OTRO\",\"cantidad\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("SKU recibido")));

        assertThat(stockDe(negro)).isEqualTo(7);
    }

    @Test
    @DisplayName("un consultor no cierra")
    void consultorNoCierra() throws Exception {
        String prestamo = prestar(sesion("operador"), 3);

        mockMvc.perform(post("/api/prestamos/" + prestamo + "/cierres")
                        .with(csrf()).session(sesion("consultor")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoCierre\":\"DEVOLUCION_MISMO\",\"cantidad\":1,\"destino\":\"VENDIBLE\"}"))
                .andExpect(status().isForbidden());
    }

    // --- US-19: estado de cuenta --------------------------------------------

    @Test
    @DisplayName("el estado de cuenta separa lo devuelto, lo pagado y lo pendiente")
    void estadoDeCuenta() throws Exception {
        MockHttpSession sesion = sesion("operador");
        String uno = prestar(sesion, 5);
        cerrar(sesion, uno, "{\"tipoCierre\":\"DEVOLUCION_MISMO\",\"cantidad\":2,\"destino\":\"VENDIBLE\"}");
        cerrar(sesion, uno, "{\"tipoCierre\":\"PAGO_EFECTIVO\",\"cantidad\":1,\"montoPagado\":90.00}");

        MvcResult lista = mockMvc.perform(get("/api/terceros").session(sesion)).andReturn();
        String terceroId = com.jayway.jsonpath.JsonPath.read(
                lista.getResponse().getContentAsString(), "$[0].id");

        mockMvc.perform(get("/api/terceros/" + terceroId + "/estado-cuenta").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tercero.nombre").value("Óptica del Centro"))
                .andExpect(jsonPath("$.unidadesPendientes").value(2))
                .andExpect(jsonPath("$.unidadesDevueltasEnProducto").value(2))
                .andExpect(jsonPath("$.unidadesPagadasEnEfectivo").value(1))
                .andExpect(jsonPath("$.totalPagadoEnEfectivo").value(90.00))
                // US-19: lo pendiente valorizado al costo. 2 x 40.00
                .andExpect(jsonPath("$.valorPendiente").value(80.00));
    }

    @Test
    @DisplayName("un consultor sí lee el estado de cuenta: US-19 es de ese rol")
    void consultorLeeElEstadoDeCuenta() throws Exception {
        prestar(sesion("operador"), 2);
        MockHttpSession consultor = sesion("consultor");

        MvcResult lista = mockMvc.perform(get("/api/terceros").session(consultor)).andReturn();
        String terceroId = com.jayway.jsonpath.JsonPath.read(
                lista.getResponse().getContentAsString(), "$[0].id");

        mockMvc.perform(get("/api/terceros/" + terceroId + "/estado-cuenta").session(consultor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unidadesPendientes").value(2));
    }

    @Test
    @DisplayName("el documento del tercero es único y el mensaje dice de quién es")
    void documentoUnico() throws Exception {
        MockHttpSession sesion = sesion("operador");
        prestar(sesion, 1);

        mockMvc.perform(post("/api/terceros")
                        .with(csrf()).session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Otro\",\"documentoIdentidad\":\"12345678\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("Óptica del Centro")));
    }
}
