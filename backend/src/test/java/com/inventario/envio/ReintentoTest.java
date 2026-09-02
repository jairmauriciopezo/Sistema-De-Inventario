package com.inventario.envio;

import com.inventario.LimpiezaDeDatos;
import com.inventario.catalogo.Producto;
import com.inventario.catalogo.ProductoRepository;
import com.inventario.catalogo.Sku;
import com.inventario.publicacion.Canal;
import com.inventario.publicacion.CanalRepository;
import com.inventario.publicacion.Publicacion;
import com.inventario.publicacion.PublicacionRepository;
import com.inventario.seguridad.SoporteSeguridadTest;
import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-22: la cola reintenta con espera creciente, se rinde y se puede forzar. */
@SpringBootTest(properties = "inventario.imagenes.ruta=${java.io.tmpdir}/inventario-reintento")
@AutoConfigureMockMvc
@Import({SoporteSeguridadTest.class, ReintentoTest.CanalesDePrueba.class})
class ReintentoTest {

    @TestConfiguration
    static class CanalesDePrueba {
        @Bean ClienteDeCanalDePrueba web() { return new ClienteDeCanalDePrueba("WEB"); }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private CanalRepository canalRepository;
    @Autowired private PublicacionRepository publicacionRepository;
    @Autowired private EnvioRepository envioRepository;
    @Autowired private EnvioService envioService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LimpiezaDeDatos limpieza;
    @Autowired private ClienteDeCanalDePrueba web;

    private Sku negro;
    private MockHttpSession operador;

    @BeforeEach
    void sembrar() throws Exception {
        limpieza.todo();
        web.reiniciar();

        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);

        Producto producto = new Producto();
        producto.setCodigo("P001");
        producto.setNombre("Armazón Aviator");
        negro = new Sku();
        negro.setSku("ARM-AVI-NEG");
        negro.setUpc("7501234567890");
        producto.agregarSku(negro);
        productoRepository.save(producto);

        Canal web = canalRepository.findAll().stream()
                .filter(c -> c.getCodigo().equals("WEB")).findFirst().orElseThrow();
        web.setActivo(true);
        canalRepository.save(web);

        Publicacion publicacion = new Publicacion();
        publicacion.setSku(negro);
        publicacion.setCanal(web);
        publicacion.setSkuExterno("WEB-001");
        publicacionRepository.save(publicacion);

        operador = sesion("operador");
        contar(12);
        despacharTodo();
        envioRepository.deleteAll();
        this.web.llamadas.clear();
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

    private void contar(int cantidad) throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/inventario-inicial")
                        .with(csrf()).session(operador).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidad\":%d,\"costoUnitario\":40.00}".formatted(cantidad)))
                .andExpect(status().isCreated());
    }

    private void vender(int cantidad) throws Exception {
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/salida")
                        .with(csrf()).session(operador).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SALIDA_VENTA_PRESENCIAL\",\"cantidad\":%d}".formatted(cantidad)))
                .andExpect(status().isCreated());
    }

    private int despacharTodo() {
        int enviados = 0;
        for (UUID id : envioService.porDespachar(100)) {
            if (envioService.despacharUno(id)) {
                enviados++;
            }
        }
        return enviados;
    }

    private Envio unico() {
        List<Envio> todos = envioRepository.findAll();
        assertThat(todos).hasSize(1);
        return todos.getFirst();
    }

    /** Adelanta el reloj de la cola sin dormir el test. */
    private void vencerLaEspera() {
        Envio envio = unico();
        envio.setProximoIntentoEn(OffsetDateTime.now().minusSeconds(1));
        envioRepository.save(envio);
    }

    // --- criterios de aceptación --------------------------------------------

    @Test
    @DisplayName("un envío fallido se reintenta, y la espera crece con cada intento")
    void laEsperaCrece() throws Exception {
        web.falloConMensaje = "La tienda respondió 503.";
        vender(2);

        despacharTodo();
        Envio primerFallo = unico();
        assertThat(primerFallo.getEstado()).isEqualTo(EstadoEnvio.PENDIENTE);
        assertThat(primerFallo.getIntentos()).isEqualTo(1);
        // Un minuto: no se reintenta al instante contra una plataforma caída.
        assertThat(primerFallo.getProximoIntentoEn()).isAfter(OffsetDateTime.now().plusSeconds(30));

        // Y mientras espera, el trabajador no lo toca.
        assertThat(envioService.porDespachar(100)).isEmpty();

        vencerLaEspera();
        despacharTodo();
        Envio segundoFallo = unico();
        assertThat(segundoFallo.getIntentos()).isEqualTo(2);
        assertThat(segundoFallo.getProximoIntentoEn())
                .isAfter(OffsetDateTime.now().plus(Duration.ofMinutes(4)));
    }

    @Test
    @DisplayName("agotados los intentos deja de intentar y queda visible en el panel")
    void seRindeYSeVe() throws Exception {
        web.falloConMensaje = "La tienda respondió 503.";
        vender(2);

        for (int intento = 0; intento < EsperaDeReintento.INTENTOS; intento++) {
            vencerLaEspera();
            despacharTodo();
        }

        Envio agotado = unico();
        assertThat(agotado.getEstado()).isEqualTo(EstadoEnvio.FALLIDO);
        assertThat(agotado.getIntentos()).isEqualTo(EsperaDeReintento.INTENTOS);
        // Rendido de verdad: ni forzando el reloj vuelve a salir solo.
        vencerLaEspera();
        assertThat(envioService.porDespachar(100)).isEmpty();

        mockMvc.perform(get("/api/envios").session(operador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fallidos").value(1))
                .andExpect(jsonPath("$.pendientes").value(0))
                .andExpect(jsonPath("$.fallados[0].sku").value("ARM-AVI-NEG"))
                .andExpect(jsonPath("$.fallados[0].canal").value("Página web"))
                .andExpect(jsonPath("$.fallados[0].intentos").value(EsperaDeReintento.INTENTOS))
                .andExpect(jsonPath("$.fallados[0].ultimoError", containsString("503")));
    }

    @Test
    @DisplayName("forzar la cola devuelve los intentos y lo saca en la pasada siguiente")
    void forzarLaColaLoDesbloquea() throws Exception {
        web.falloConMensaje = "La tienda respondió 503.";
        vender(2);
        for (int intento = 0; intento < EsperaDeReintento.INTENTOS; intento++) {
            vencerLaEspera();
            despacharTodo();
        }
        assertThat(unico().getEstado()).isEqualTo(EstadoEnvio.FALLIDO);

        web.falloConMensaje = null;
        mockMvc.perform(post("/api/envios/reenviar").with(csrf()).session(operador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.envios").value(1));

        assertThat(despacharTodo()).isEqualTo(1);
        assertThat(unico().getEstado()).isEqualTo(EstadoEnvio.ENVIADO);
        assertThat(web.llamadas).hasSize(1);
    }

    @Test
    @DisplayName("forzar un SKU reencola el valor de hoy, aunque no haya cambiado")
    void forzarUnSkuReencolaLoQueValeAhora() throws Exception {
        vender(2);
        despacharTodo();
        assertThat(unico().getEstado()).isEqualTo(EstadoEnvio.ENVIADO);
        web.llamadas.clear();

        // Nada se movió: la regla 5 diría que no hay nada que enviar. Forzar es
        // la excepción explícita, y la pide una persona.
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/reenviar").with(csrf()).session(operador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.envios").value(1));

        assertThat(despacharTodo()).isEqualTo(1);
        assertThat(web.llamadas).containsExactly(new ClienteDeCanalDePrueba.Llamada("WEB-001", 10));
    }

    @Test
    @DisplayName("una venta nueva reusa el envío que se había rendido, no deja el fallo colgado")
    void elFalloViejoNoQuedaContandoParaSiempre() throws Exception {
        web.falloConMensaje = "La tienda respondió 503.";
        vender(2);
        for (int intento = 0; intento < EsperaDeReintento.INTENTOS; intento++) {
            vencerLaEspera();
            despacharTodo();
        }
        assertThat(unico().getEstado()).isEqualTo(EstadoEnvio.FALLIDO);

        // El canal debe UN número, así que tiene UN mensaje: la venta nueva lo
        // reemplaza en vez de dejar un fallo que el panel reportaría para
        // siempre aunque ya esté al día.
        web.falloConMensaje = null;
        vender(1);

        Envio envio = unico();
        assertThat(envio.getEstado()).isEqualTo(EstadoEnvio.PENDIENTE);
        assertThat(envio.getCantidad()).isEqualTo(9);
        // Y con presupuesto nuevo: si heredara los 5 gastados nacería muerto.
        assertThat(envio.getIntentos()).isZero();

        assertThat(despacharTodo()).isEqualTo(1);
        mockMvc.perform(get("/api/envios").session(operador))
                .andExpect(jsonPath("$.fallidos").value(0))
                .andExpect(jsonPath("$.pendientes").value(0));
    }

    @Test
    @DisplayName("un SKU que se mueve mucho no reinicia el reloj de una plataforma caída")
    void laVentaNoReiniciaLaEsperaEnCurso() throws Exception {
        web.falloConMensaje = "La tienda respondió 503.";
        vender(2);
        despacharTodo();
        OffsetDateTime esperaOriginal = unico().getProximoIntentoEn();
        assertThat(unico().getIntentos()).isEqualTo(1);

        vender(1);

        Envio envio = unico();
        assertThat(envio.getCantidad()).isEqualTo(9);
        // Conserva el intento gastado y su espera: si cada venta reiniciara el
        // reloj, un SKU con movimiento martillaría una plataforma caída sin
        // llegar nunca al panel.
        assertThat(envio.getIntentos()).isEqualTo(1);
        assertThat(envio.getProximoIntentoEn()).isEqualTo(esperaOriginal);
    }

    @Test
    @DisplayName("el consultor mira la cola pero no la fuerza")
    void mirarNoEsEscribir() throws Exception {
        MockHttpSession consultor = sesion("consultor");

        mockMvc.perform(get("/api/envios").session(consultor)).andExpect(status().isOk());
        mockMvc.perform(post("/api/envios/reenviar").with(csrf()).session(consultor))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/skus/" + negro.getId() + "/reenviar").with(csrf()).session(consultor))
                .andExpect(status().isForbidden());
    }
}
