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

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US-21: el stock sale hacia las plataformas cuando el valor calculado cambia,
 * una sola vez por cambio, y lo que se dijo queda registrado.
 */
@SpringBootTest(properties = "inventario.imagenes.ruta=${java.io.tmpdir}/inventario-envio")
@AutoConfigureMockMvc
@Import({SoporteSeguridadTest.class, EnvioTest.CanalesDePrueba.class})
class EnvioTest {

    @TestConfiguration
    static class CanalesDePrueba {
        @Bean ClienteDeCanalDePrueba web() { return new ClienteDeCanalDePrueba("WEB"); }
        @Bean ClienteDeCanalDePrueba falabella() { return new ClienteDeCanalDePrueba("FALABELLA"); }
        @Bean ClienteDeCanalDePrueba ripley() { return new ClienteDeCanalDePrueba("RIPLEY"); }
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
    @Autowired private ClienteDeCanalDePrueba falabella;
    @Autowired private ClienteDeCanalDePrueba ripley;

    private Sku negro;
    private MockHttpSession operador;

    @BeforeEach
    void sembrar() throws Exception {
        limpieza.todo();
        web.reiniciar();
        falabella.reiniciar();
        ripley.reiniciar();

        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);

        Producto producto = new Producto();
        producto.setCodigo("P001");
        producto.setNombre("Armazón Aviator");
        negro = new Sku();
        negro.setSku("ARM-AVI-NEG");
        negro.setUpc("7501234567890");
        producto.agregarSku(negro);
        productoRepository.save(producto);

        // Los tres canales encendidos y con el código que usa cada plataforma.
        for (Canal canal : canalRepository.findAll()) {
            canal.setActivo(true);
            canalRepository.save(canal);
            publicar(canal, canal.getCodigo() + "-001");
        }

        operador = sesion("operador");
        contar(12);
        // El inventario inicial ya es un movimiento y ya encola: se despacha
        // acá para que cada caso arranque con las plataformas al día y la cola
        // vacía, no porque contar no cuente.
        despacharTodo();
        envioRepository.deleteAll();
        web.llamadas.clear();
        falabella.llamadas.clear();
        ripley.llamadas.clear();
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

    private Publicacion publicar(Canal canal, String skuExterno) {
        Publicacion publicacion = new Publicacion();
        publicacion.setSku(negro);
        publicacion.setCanal(canal);
        publicacion.setSkuExterno(skuExterno);
        return publicacionRepository.save(publicacion);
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

    private List<Envio> cola() {
        return envioRepository.findAll().stream()
                .sorted(Comparator.comparing(Envio::getCreadoEn))
                .toList();
    }

    /**
     * Con open-in-view apagado, recorrer envio -> publicacion -> canal fuera de
     * una transacción falla. El id de un proxy perezoso sí se puede leer, así
     * que el canal se resuelve con la consulta que ya trae canal y sku.
     */
    private String canalDe(Envio envio) {
        UUID publicacionId = envio.getPublicacion().getId();
        return publicaciones().stream()
                .filter(p -> p.getId().equals(publicacionId))
                .findFirst().orElseThrow()
                .getCanal().getCodigo();
    }

    private List<Publicacion> publicaciones() {
        return publicacionRepository.deLosSkus(List.of(negro.getId()));
    }

    private Envio envioDe(String codigoDeCanal) {
        return cola().stream()
                .filter(e -> canalDe(e).equals(codigoDeCanal))
                .findFirst().orElseThrow();
    }

    /**
     * US-22 pone una espera creciente entre intentos. Los casos de US-21 miran
     * el despacho, no el reloj, así que la adelantan en vez de dormir.
     */
    private void vencerLaEspera(String codigoDeCanal) {
        Envio envio = envioDe(codigoDeCanal);
        envio.setProximoIntentoEn(java.time.OffsetDateTime.now().minusSeconds(1));
        envioRepository.save(envio);
    }

    private Publicacion publicacionDe(String codigoDeCanal) {
        return publicaciones().stream()
                .filter(p -> p.getCanal().getCodigo().equals(codigoDeCanal))
                .findFirst().orElseThrow();
    }

    // --- criterios de aceptación --------------------------------------------

    @Test
    @DisplayName("una venta encola los tres canales, no solo el que la originó")
    void encolaTodosLosCanalesAfectados() throws Exception {
        vender(2);

        assertThat(cola()).hasSize(3);
        assertThat(cola()).allSatisfy(envio -> {
            assertThat(envio.getEstado()).isEqualTo(EstadoEnvio.PENDIENTE);
            assertThat(envio.getCantidad()).isEqualTo(10);
        });
    }

    @Test
    @DisplayName("si el valor calculado no cambia no se encola nada")
    void elValorQueNoSeMueveNoViaja() throws Exception {
        // Tope 3 con 12 en stock: se publican 3. Vender 2 deja 10, y 3 sigue
        // siendo 3. Regla 5: lo que dispara el envío es el valor calculado.
        for (Publicacion publicacion : publicaciones()) {
            publicacion.setTope(3);
            publicacionRepository.save(publicacion);
        }
        vender(1);
        despacharTodo();
        envioRepository.deleteAll();

        vender(2);

        assertThat(cola()).isEmpty();
    }

    @Test
    @DisplayName("tres movimientos seguidos deben un solo mensaje, con el valor final")
    void unSoloMensajePorPublicacion() throws Exception {
        vender(1);
        vender(1);
        vender(1);

        // Regla 5: la plataforma tiene que enterarse de 9, no de 11, 10 y 9.
        assertThat(cola()).hasSize(3);
        assertThat(cola()).allMatch(envio -> envio.getCantidad() == 9);
    }

    @Test
    @DisplayName("el stock en cero se despacha antes que el resto")
    void elCeroSalePrimero() throws Exception {
        vender(2);
        List<UUID> conStock = envioService.porDespachar(100);
        assertThat(conStock).hasSize(3);

        vender(10);

        List<UUID> enCero = envioService.porDespachar(100);
        assertThat(envioRepository.findAllById(enCero))
                .allMatch(envio -> envio.getCantidad() == 0);
        // Y siguen siendo tres mensajes: el cero reemplazó al pendiente.
        assertThat(enCero).hasSize(3);
    }

    @Test
    @DisplayName("un envío aceptado deja fecha, canal, valor anterior, valor nuevo y resultado")
    void loQueSeDijoQuedaRegistrado() throws Exception {
        vender(2);

        assertThat(despacharTodo()).isEqualTo(3);

        Envio envio = cola().stream()
                .filter(e -> canalDe(e).equals("WEB"))
                .findFirst().orElseThrow();
        assertThat(envio.getEstado()).isEqualTo(EstadoEnvio.ENVIADO);
        assertThat(envio.getEnviadoEn()).isNotNull();
        assertThat(envio.getCantidadAnterior()).isEqualTo(12);
        assertThat(envio.getCantidad()).isEqualTo(10);
        assertThat(envio.getUltimoError()).isNull();

        assertThat(web.llamadas).containsExactly(new ClienteDeCanalDePrueba.Llamada("WEB-001", 10));
        assertThat(falabella.llamadas).hasSize(1);
        assertThat(ripley.llamadas).hasSize(1);

        // Solo un acuse real escribe lo que la plataforma ya sabe.
        assertThat(publicacionDe("WEB").getUltimaCantidadEnviada()).isEqualTo(10);
    }

    @Test
    @DisplayName("un envío fallido no escribe lo que la plataforma nunca supo")
    void elFalloNoMienteSobreLoEnviado() throws Exception {
        web.falloConMensaje = "La tienda respondió 503.";
        vender(2);

        assertThat(despacharTodo()).isEqualTo(2);

        Envio fallido = envioDe("WEB");
        // US-22: un intento gastado, con su motivo escrito. Todavía no se
        // rinde: para eso están los cinco intentos.
        assertThat(fallido.getIntentos()).isEqualTo(1);
        assertThat(fallido.getUltimoError()).contains("503");
        assertThat(publicacionDe("WEB").getUltimaCantidadEnviada()).isEqualTo(12);

        // Y como el canal sigue debiendo 10, el próximo movimiento lo vuelve a
        // encolar en vez de darlo por dicho.
        web.falloConMensaje = null;
        vender(1);
        vencerLaEspera("WEB");
        despacharTodo();
        assertThat(publicacionDe("WEB").getUltimaCantidadEnviada()).isEqualTo(9);
    }

    @Test
    @DisplayName("un canal encendido sin credenciales lo dice con todas sus letras")
    void elCanalSinCredencialesSeVe() throws Exception {
        web.configurado = false;
        vender(2);

        despacharTodo();

        Envio envio = envioDe("WEB");
        assertThat(envio.getIntentos()).isEqualTo(1);
        assertThat(envio.getUltimoError()).contains("no tiene credenciales configuradas");
    }

    @Test
    @DisplayName("un canal apagado no recibe nada")
    void elCanalApagadoNoRecibeNada() throws Exception {
        Canal apagado = canalRepository.findAll().stream()
                .filter(c -> c.getCodigo().equals("RIPLEY")).findFirst().orElseThrow();
        apagado.setActivo(false);
        canalRepository.save(apagado);

        vender(2);

        assertThat(cola()).hasSize(2);
        assertThat(cola()).noneMatch(e -> canalDe(e).equals("RIPLEY"));
    }

    @Test
    @DisplayName("sin código externo no se encola: la plataforma no conoce ese producto")
    void sinCodigoExternoNoHayMensaje() throws Exception {
        Publicacion sinCodigo = publicacionDe("FALABELLA");
        sinCodigo.setSkuExterno(null);
        publicacionRepository.save(sinCodigo);

        vender(2);

        assertThat(cola()).hasSize(2);
        assertThat(cola()).noneMatch(e -> canalDe(e).equals("FALABELLA"));
    }

    @Test
    @DisplayName("rule 6: el cliente de canal no tiene por dónde leer stock")
    void elStockViajaEnUnSoloSentido() {
        // Si algún día aparece un leerStock acá, la regla 6 se rompió en la
        // única capa que habla con las plataformas.
        assertThat(ClienteDeCanal.class.getDeclaredMethods())
                .extracting(java.lang.reflect.Method::getName)
                .containsExactlyInAnyOrder("codigo", "estaConfigurado", "publicarStock");
    }
}
