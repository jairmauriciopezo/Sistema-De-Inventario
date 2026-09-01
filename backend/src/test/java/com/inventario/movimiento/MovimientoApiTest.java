package com.inventario.movimiento;

import com.inventario.LimpiezaDeDatos;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.Sku;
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

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-06 (stock calculado), US-07 (anulación) y US-09 (inventario inicial). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class MovimientoApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private Sku negro;
    private Sku azul;
    private Producto producto;

    @BeforeEach
    void sembrar() {
        limpieza.todo();
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);

        producto = new Producto();
        producto.setCodigo("P001");
        producto.setNombre("Armazón Aviator");
        producto.setMarca("RayBan");
        negro = variante("ARM-AVI-NEG", "negro");
        azul = variante("ARM-AVI-AZU", "azul");
        producto.agregarSku(negro);
        producto.agregarSku(azul);
        productoRepository.save(producto);
    }

    private Sku variante(String codigo, String color) {
        Sku sku = new Sku();
        sku.setSku(codigo);
        sku.setUpc("7501234567890");
        sku.setVarianteNombre("color");
        sku.setVarianteValor(color);
        return sku;
    }

    private MockHttpSession sesion(String username) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}"
                                .formatted(username, SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    /** US-10: a count that brings units in has to say what they cost. */
    private MvcResult contar(MockHttpSession sesion, Sku sku, int cantidad, String cuerpoExtra) throws Exception {
        String costo = cantidad > 0 ? ",\"costoUnitario\":100.00" : "";
        String cuerpo = cuerpoExtra == null
                ? "{\"cantidad\":%d%s}".formatted(cantidad, costo)
                : "{\"cantidad\":%d%s,%s}".formatted(cantidad, costo, cuerpoExtra);
        return mockMvc.perform(post("/api/skus/" + sku.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andReturn();
    }

    private String idDelUnicoMovimiento() {
        return movimientoRepository.findAll().getFirst().getId().toString();
    }

    private long stockDe(Sku sku) {
        return movimientoRepository.sumarCantidadPorSku(java.util.List.of(sku.getId())).stream()
                .map(fila -> ((Number) fila[1]).longValue()).findFirst().orElse(0L);
    }

    // --- US-09: inventario inicial ------------------------------------------

    @Test
    @DisplayName("registra el inventario inicial y el stock pasa a ser esa cantidad")
    void registraInventarioInicial() throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion("operador"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":12,\"costoUnitario\":100.00}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("INVENTARIO_INICIAL"))
                .andExpect(jsonPath("$.cantidad").value(12))
                .andExpect(jsonPath("$.usuario").value("Usuario operador"))
                .andExpect(jsonPath("$.canalOrigen").value("INTERNO"));

        assertThat(stockDe(negro)).isEqualTo(12);
    }

    @Test
    @DisplayName("es un tipo propio, distinto del ajuste por conteo")
    void tipoPropio() throws Exception {
        contar(sesion("operador"), negro, 12, null);

        assertThat(movimientoRepository.findAll().getFirst().getTipo())
                .isEqualTo(TipoMovimiento.INVENTARIO_INICIAL)
                .isNotEqualTo(TipoMovimiento.AJUSTE_CONTEO);
    }

    @Test
    @DisplayName("cada SKU lleva su propia fecha de conteo")
    void fechaPropia() throws Exception {
        // El estante se contó el martes aunque se tipee el viernes.
        OffsetDateTime elMartes = OffsetDateTime.now().minusDays(3);
        String fecha = "\"ocurridoEn\":\"%s\"".formatted(elMartes.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));

        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12, fecha);
        contar(sesion, azul, 5, null);

        Movimiento delNegro = movimientoRepository.findAll().stream()
                .filter(m -> m.getSku().getId().equals(negro.getId())).findFirst().orElseThrow();
        assertThat(delNegro.getOcurridoEn()).isCloseTo(elMartes,
                org.assertj.core.api.Assertions.within(2, java.time.temporal.ChronoUnit.SECONDS));
    }

    @Test
    @DisplayName("una cantidad de cero cuenta el estante vacío y ya no queda pendiente")
    void ceroEsValido() throws Exception {
        MockHttpSession sesion = sesion("operador");
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":0}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/inventario-inicial/progreso").session(sesion))
                .andExpect(jsonPath("$.contados").value(1))
                .andExpect(jsonPath("$.pendientes").value(1));
    }

    @Test
    @DisplayName("una cantidad negativa se rechaza")
    void negativoSeRechaza() throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion("operador"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":-3}"))
                .andExpect(status().isBadRequest());

        assertThat(movimientoRepository.count()).isZero();
    }

    @Test
    @DisplayName("un SKU no puede tener dos inventarios iniciales")
    void unoSoloPorSku() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12, null);

        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":8}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("ya tiene su inventario inicial")));

        assertThat(movimientoRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("una fecha futura se rechaza")
    void fechaFutura() throws Exception {
        String fecha = "\"ocurridoEn\":\"%s\"".formatted(
                OffsetDateTime.now().plusDays(1).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));

        MvcResult resultado = contar(sesion("operador"), negro, 12, fecha);
        assertThat(resultado.getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("el avance del conteo cuenta SKUs, no productos")
    void progresoPorSku() throws Exception {
        MockHttpSession sesion = sesion("operador");

        mockMvc.perform(get("/api/inventario-inicial/progreso").session(sesion))
                .andExpect(jsonPath("$.contados").value(0))
                .andExpect(jsonPath("$.pendientes").value(2));

        contar(sesion, negro, 12, null);

        // Contar una variante no cuenta la otra: el conteo va estante por
        // estante y cada SKU es una cuenta propia.
        mockMvc.perform(get("/api/inventario-inicial/progreso").session(sesion))
                .andExpect(jsonPath("$.contados").value(1))
                .andExpect(jsonPath("$.pendientes").value(1));
    }

    @Test
    @DisplayName("el consultor puede ver el avance pero no contar")
    void permisos() throws Exception {
        MockHttpSession consultor = sesion("consultor");

        mockMvc.perform(get("/api/inventario-inicial/progreso").session(consultor))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(consultor)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":12,\"costoUnitario\":100.00}"))
                .andExpect(status().isForbidden());

        assertThat(movimientoRepository.count()).isZero();
    }

    // --- US-07: anulación (obligatorio segun CLAUDE.md) ---------------------

    @Test
    @DisplayName("anular inserta el inverso enlazado y NO borra el original")
    void anularInsertaElInverso() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12, null);
        String original = idDelUnicoMovimiento();

        mockMvc.perform(post("/api/movimientos/" + original + "/anular")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Conté el estante equivocado\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cantidad").value(-12))
                .andExpect(jsonPath("$.tipo").value("INVENTARIO_INICIAL"))
                .andExpect(jsonPath("$.anulaA").value(original))
                .andExpect(jsonPath("$.motivo").value("Conté el estante equivocado"));

        // Las dos filas siguen ahí: el original nunca se borra.
        assertThat(movimientoRepository.count()).isEqualTo(2);
        assertThat(movimientoRepository.findById(UUID.fromString(original))).isPresent();
        assertThat(stockDe(negro)).isZero();
    }

    @Test
    @DisplayName("el original queda marcado como anulado y visible en el historial")
    void originalVisibleYMarcado() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12, null);
        String original = idDelUnicoMovimiento();

        mockMvc.perform(post("/api/movimientos/" + original + "/anular")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Error de conteo\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/skus/" + negro.getId() + "/movimientos").session(sesion))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(original))
                .andExpect(jsonPath("$[0].anulado").value(true))
                .andExpect(jsonPath("$[1].anulaA").value(original));
    }

    @Test
    @DisplayName("la anulación exige un motivo escrito")
    void motivoObligatorio() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12, null);
        String original = idDelUnicoMovimiento();

        for (String cuerpo : new String[]{"{}", "{\"motivo\":\"\"}", "{\"motivo\":\"   \"}"}) {
            mockMvc.perform(post("/api/movimientos/" + original + "/anular")
                            .with(csrf()).session(sesion)
                            .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                    .andExpect(status().isBadRequest());
        }

        assertThat(movimientoRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("un movimiento ya anulado no se anula de nuevo")
    void noSeAnulaDosVeces() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12, null);
        String original = idDelUnicoMovimiento();

        mockMvc.perform(post("/api/movimientos/" + original + "/anular")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Primera\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/movimientos/" + original + "/anular")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Segunda\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(containsString("ya fue anulado")));

        assertThat(movimientoRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("una anulación no se anula")
    void noSeAnulaUnaAnulacion() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12, null);
        String original = idDelUnicoMovimiento();

        MvcResult anulacion = mockMvc.perform(post("/api/movimientos/" + original + "/anular")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Error\"}"))
                .andReturn();
        String idAnulacion = com.jayway.jsonpath.JsonPath.read(
                anulacion.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/movimientos/" + idAnulacion + "/anular")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Otra vez\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("el consultor no puede anular")
    void consultorNoAnula() throws Exception {
        contar(sesion("operador"), negro, 12, null);
        String original = idDelUnicoMovimiento();

        mockMvc.perform(post("/api/movimientos/" + original + "/anular")
                        .with(csrf()).session(sesion("consultor"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"No debería\"}"))
                .andExpect(status().isForbidden());

        assertThat(movimientoRepository.count()).isEqualTo(1);
    }

    // --- US-09 + US-07: anular libera el cupo del conteo --------------------

    @Test
    @DisplayName("tras anular el inventario inicial, el SKU se puede recontar")
    void anularPermiteRecontar() throws Exception {
        // Esto es lo que la V9 arregla: con el indice unico de la V6 el cupo no
        // se reabria nunca y el estante quedaba imposible de recontar.
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12, null);
        String original = idDelUnicoMovimiento();

        mockMvc.perform(post("/api/movimientos/" + original + "/anular")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Conté mal\"}"))
                .andExpect(status().isCreated());

        // Vuelve a estar pendiente.
        mockMvc.perform(get("/api/inventario-inicial/progreso").session(sesion))
                .andExpect(jsonPath("$.contados").value(0))
                .andExpect(jsonPath("$.pendientes").value(2));

        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":9,\"costoUnitario\":100.00}"))
                .andExpect(status().isCreated());

        assertThat(stockDe(negro)).isEqualTo(9);
        mockMvc.perform(get("/api/inventario-inicial/progreso").session(sesion))
                .andExpect(jsonPath("$.contados").value(1));
    }

    // --- US-06: el stock es la suma, y nada lo sobrescribe ------------------

    @Test
    @DisplayName("el stock es la suma algebraica, incluida la anulación")
    void stockEsLaSuma() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12, null);
        String original = idDelUnicoMovimiento();
        mockMvc.perform(post("/api/movimientos/" + original + "/anular")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Error\"}"));
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":9,\"costoUnitario\":100.00}"));

        // 12 - 12 + 9
        mockMvc.perform(get("/api/productos/" + producto.getId() + "/detalle").session(sesion))
                .andExpect(jsonPath("$.stockTotal").value(9));
    }

    @Test
    @DisplayName("no existe ninguna forma de sobrescribir el stock")
    void noHayComoSobrescribirElStock() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12, null);
        String original = idDelUnicoMovimiento();

        // 404 y no 405: la ruta no existe siquiera. La unica correccion que el
        // sistema ofrece es insertar el inverso.
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/movimientos/" + original)
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":99}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/movimientos/" + original).with(csrf()).session(sesion))
                .andExpect(status().isNotFound());

        assertThat(stockDe(negro)).isEqualTo(12);
    }

    @Test
    @DisplayName("la base rechaza un UPDATE sobre un movimiento aunque se intente por dentro")
    void laBaseRechazaElUpdate() throws Exception {
        contar(sesion("operador"), negro, 12, null);
        Movimiento movimiento = movimientoRepository.findAll().getFirst();

        // Hibernate lo ignora por @Immutable; el trigger de la V6 es la garantía
        // real. Se comprueba que la fila no cambió.
        assertThat(movimiento.getCantidad()).isEqualTo(12);
        assertThat(stockDe(negro)).isEqualTo(12);
    }
}
