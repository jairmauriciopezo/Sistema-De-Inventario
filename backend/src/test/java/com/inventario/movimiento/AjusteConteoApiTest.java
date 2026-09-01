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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-08: ajuste por conteo físico. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class AjusteConteoApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private MovimientoRepository movimientoRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;

    private Sku negro;
    private Sku azul;

    @BeforeEach
    void sembrar() {
        limpieza.todo();
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);

        Producto producto = new Producto();
        producto.setCodigo("P001");
        producto.setNombre("Armazón Aviator");
        negro = variante("ARM-AVI-NEG", "negro");
        azul = variante("ARM-AVI-AZU", "azul");
        producto.agregarSku(negro);
        producto.agregarSku(azul);
        productoRepository.save(producto);
    }

    private Sku variante(String codigo, String color) {
        Sku sku = new Sku();
        sku.setSku(codigo);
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

    private void contar(MockHttpSession sesion, Sku sku, int cantidad) throws Exception {
        mockMvc.perform(post("/api/skus/" + sku.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidad\":%d,\"costoUnitario\":100.00}".formatted(cantidad)))
                .andExpect(status().isCreated());
    }

    /**
     * US-10: the cost travels because the screen cannot know whether the count
     * will turn out to be a surplus. The service only demands it when it is.
     */
    private MvcResult ajustar(MockHttpSession sesion, Sku sku, int contada, String motivo) throws Exception {
        return ajustar(sesion, sku, contada, motivo, ",\"costoUnitario\":100.00");
    }

    private MvcResult ajustar(MockHttpSession sesion, Sku sku, int contada, String motivo,
                              String cuerpoExtra) throws Exception {
        return mockMvc.perform(post("/api/skus/" + sku.getId() + "/ajuste-conteo")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidadContada\":%d,\"motivo\":\"%s\"%s}"
                                .formatted(contada, motivo, cuerpoExtra)))
                .andReturn();
    }

    private long stockDe(Sku sku) {
        return movimientoRepository.sumarCantidadPorSku(List.of(sku.getId())).stream()
                .map(fila -> ((Number) fila[1]).longValue()).findFirst().orElse(0L);
    }

    // --- Criterio 1 y 2: el sistema calcula la diferencia ------------------

    @Test
    @DisplayName("contar de menos genera un movimiento negativo por la diferencia")
    void faltaMercaderia() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12);

        mockMvc.perform(post("/api/skus/" + negro.getId() + "/ajuste-conteo")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidadContada\":9,\"motivo\":\"Faltaban tres en el estante\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockAnterior").value(12))
                .andExpect(jsonPath("$.cantidadContada").value(9))
                .andExpect(jsonPath("$.diferencia").value(-3))
                .andExpect(jsonPath("$.stockResultante").value(9))
                .andExpect(jsonPath("$.movimiento.tipo").value("AJUSTE_CONTEO"))
                .andExpect(jsonPath("$.movimiento.cantidad").value(-3))
                .andExpect(jsonPath("$.movimiento.motivo").value("Faltaban tres en el estante"));

        assertThat(stockDe(negro)).isEqualTo(9);
    }

    @Test
    @DisplayName("contar de más genera un movimiento positivo")
    void sobraMercaderia() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12);

        ajustar(sesion, negro, 15, "Aparecieron tres en la vitrina");

        assertThat(stockDe(negro)).isEqualTo(15);
        assertThat(movimientoRepository.findAll().stream()
                .filter(m -> m.getTipo() == TipoMovimiento.AJUSTE_CONTEO)
                .findFirst().orElseThrow().getCantidad()).isEqualTo(3);
    }

    @Test
    @DisplayName("ajustar un SKU sin movimientos parte de cero")
    void desdeCero() throws Exception {
        MockHttpSession sesion = sesion("operador");

        mockMvc.perform(post("/api/skus/" + negro.getId() + "/ajuste-conteo")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidadContada\":4,\"motivo\":\"Conteo de vitrina\",\"costoUnitario\":100.00}"))
                .andExpect(jsonPath("$.stockAnterior").value(0))
                .andExpect(jsonPath("$.diferencia").value(4));

        assertThat(stockDe(negro)).isEqualTo(4);
    }

    @Test
    @DisplayName("el motivo es obligatorio")
    void motivoObligatorio() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12);

        for (String cuerpo : new String[]{
                "{\"cantidadContada\":9}",
                "{\"cantidadContada\":9,\"motivo\":\"\"}",
                "{\"cantidadContada\":9,\"motivo\":\"   \"}"}) {
            mockMvc.perform(post("/api/skus/" + negro.getId() + "/ajuste-conteo")
                            .with(csrf()).session(sesion)
                            .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                    .andExpect(status().isBadRequest());
        }

        assertThat(stockDe(negro)).isEqualTo(12);
    }

    @Test
    @DisplayName("una cantidad contada negativa se rechaza")
    void contadaNegativa() throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/ajuste-conteo")
                        .with(csrf()).session(sesion("operador"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidadContada\":-2,\"motivo\":\"Imposible\"}"))
                .andExpect(status().isBadRequest());
    }

    // --- Criterio 3: sin diferencia, sin movimiento ------------------------

    @Test
    @DisplayName("si lo contado coincide, NO se genera movimiento")
    void sinDiferenciaNoHayMovimiento() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12);
        long antes = movimientoRepository.count();

        mockMvc.perform(post("/api/skus/" + negro.getId() + "/ajuste-conteo")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidadContada\":12,\"motivo\":\"Conteo semanal\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diferencia").value(0))
                // Un movimiento de cero seria una mentira en el libro, y ademas
                // el CHECK de la V6 lo rechaza.
                .andExpect(jsonPath("$.movimiento").doesNotExist());

        assertThat(movimientoRepository.count()).isEqualTo(antes);
        assertThat(stockDe(negro)).isEqualTo(12);
    }

    // --- Criterio 4: solo el operador --------------------------------------

    @Test
    @DisplayName("el consultor no puede ajustar")
    void consultorNoAjusta() throws Exception {
        contar(sesion("operador"), negro, 12);

        mockMvc.perform(post("/api/skus/" + negro.getId() + "/ajuste-conteo")
                        .with(csrf()).session(sesion("consultor"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidadContada\":9,\"motivo\":\"No debería\"}"))
                .andExpect(status().isForbidden());

        assertThat(stockDe(negro)).isEqualTo(12);
    }

    // --- Criterio 5: por SKU, sin bloquear el resto ------------------------

    @Test
    @DisplayName("ajustar una variante no toca a la otra")
    void ajustePorSkuIndependiente() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12);
        contar(sesion, azul, 5);

        ajustar(sesion, negro, 9, "Faltaban tres");

        assertThat(stockDe(negro)).isEqualTo(9);
        // El conteo va estante por estante: la otra variante sigue intacta.
        assertThat(stockDe(azul)).isEqualTo(5);
    }

    // --- Se cruza con US-07 -------------------------------------------------

    @Test
    @DisplayName("un ajuste se puede anular y el stock vuelve")
    void ajusteAnulable() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12);
        MvcResult ajuste = ajustar(sesion, negro, 9, "Faltaban tres");
        String idAjuste = com.jayway.jsonpath.JsonPath.read(
                ajuste.getResponse().getContentAsString(), "$.movimiento.id");

        mockMvc.perform(post("/api/movimientos/" + idAjuste + "/anular")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Conté el estante equivocado\"}"))
                .andExpect(status().isCreated());

        assertThat(stockDe(negro)).isEqualTo(12);
    }

    @Test
    @DisplayName("el ajuste es un tipo propio, distinto del inventario inicial")
    void tipoDistintoDelInventarioInicial() throws Exception {
        MockHttpSession sesion = sesion("operador");
        contar(sesion, negro, 12);
        ajustar(sesion, negro, 9, "Faltaban tres");

        List<TipoMovimiento> tipos = movimientoRepository.findAll().stream()
                .map(Movimiento::getTipo).toList();
        assertThat(tipos).containsExactlyInAnyOrder(
                TipoMovimiento.INVENTARIO_INICIAL, TipoMovimiento.AJUSTE_CONTEO);
    }

    @Test
    @DisplayName("un ajuste no ocupa el cupo del inventario inicial")
    void noOcupaElCupoDelInicial() throws Exception {
        MockHttpSession sesion = sesion("operador");
        ajustar(sesion, negro, 4, "Conteo de vitrina");

        // El SKU sigue pendiente de inventario inicial: son cosas distintas.
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidad\":12,\"costoUnitario\":100.00}"))
                .andExpect(status().isCreated());

        assertThat(stockDe(negro)).isEqualTo(16);
    }
}
