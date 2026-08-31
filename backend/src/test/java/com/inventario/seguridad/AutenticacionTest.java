package com.inventario.seguridad;

import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US-35, criterio 1: el acceso exige usuario y contrasena.
 * US-35, criterio 5: la sesion expira por inactividad.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class AutenticacionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private com.inventario.LimpiezaDeDatos limpieza;

    @Autowired
    private ServerProperties serverProperties;

    @BeforeEach
    void sembrar() {
        // No @Transactional on this class: the login flow reads the usuario in
        // its own transaction, so the fixtures have to be really committed.
        limpieza.todo();
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "inactivo", RolUsuario.CONSULTOR, false);
    }

    private String cuerpo(String username, String password) {
        return "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password);
    }

    @Test
    @DisplayName("un POST anonimo sin token CSRF no entra")
    void postAnonimoSinCsrfSeRechaza() throws Exception {
        // Sin este caso, el .with(csrf()) del resto de los tests estaria
        // tapando la proteccion en lugar de ejercitarla.
        // El codigo concreto depende de si hay sesion: anonimo cae en el
        // entry point y sale 401; autenticado sale 403 (ver el caso de abajo).
        // Lo que importa es que no sea 2xx y que no abra sesion.
        MvcResult resultado = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("operador", SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().is4xxClientError())
                .andReturn();

        assertThat(resultado.getResponse().getContentAsString()).doesNotContain("OPERADOR");
    }

    @Test
    @DisplayName("con sesion abierta, un POST sin token CSRF da 403 y no cierra la sesion")
    void postAutenticadoSinCsrfSeRechaza() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("operador", SoporteSeguridadTest.PASSWORD)))
                .andReturn();

        MockHttpSession sesion = (MockHttpSession) login.getRequest().getSession(false);

        // Un logout forzado desde otro sitio no debe poder cerrar la sesion.
        mockMvc.perform(post("/api/auth/logout").session(sesion))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/auth/me").session(sesion))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("credenciales correctas devuelven el usuario y abren sesion")
    void loginCorrecto() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("operador", SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("operador"))
                .andExpect(jsonPath("$.rol").value("OPERADOR"))
                // The hash must never leave the backend.
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    @DisplayName("el username no distingue mayusculas, como el indice unico de V1")
    void loginNoDistingueMayusculas() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("OPERADOR", SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("contrasena incorrecta responde 401")
    void passwordIncorrecta() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("operador", "otra-cosa")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("usuario inexistente responde 401 sin revelar que no existe")
    void usuarioInexistente() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("fantasma", SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("usuario desactivado no puede entrar")
    void usuarioInactivo() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("inactivo", SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("credenciales vacias las rechaza la validacion del backend")
    void credencialesVacias() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("", "")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("sin sesion, un recurso protegido responde 401 y no un redirect")
    void sinSesionNoHayAcceso() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("la sesion abierta sirve para pedir /me")
    void sesionSirveParaMe() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("operador", SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();

        MockHttpSession sesion = (MockHttpSession) login.getRequest().getSession(false);

        mockMvc.perform(get("/api/auth/me").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("operador"));
    }

    @Test
    @DisplayName("el timeout de inactividad configurado son 30 minutos")
    void timeoutDeInactividadConfigurado() {
        // Lo que se comprueba es que la propiedad quede enlazada con el valor
        // esperado, que es la parte bajo nuestro control: quien la borre o la
        // cambie rompe este test. Aplicarla a la sesion es trabajo de Tomcat y
        // MockMvc no lo ejercita -- MockHttpSession ignora la propiedad. El
        // efecto observable de una sesion vencida se cubre en
        // sesionVencidaNoDaAcceso().
        assertThat(serverProperties.getServlet().getSession().getTimeout())
                .isEqualTo(Duration.ofMinutes(30));
    }

    @Test
    @DisplayName("una sesion vencida ya no da acceso")
    void sesionVencidaNoDaAcceso() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("operador", SoporteSeguridadTest.PASSWORD)))
                .andReturn();

        MockHttpSession sesion = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(sesion).isNotNull();

        // What the container does once maxInactiveInterval elapses: the session
        // is invalidated. The next request must be rejected, not served from a
        // lingering SecurityContext.
        sesion.invalidate();

        mockMvc.perform(get("/api/auth/me").session(sesion))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("logout cierra la sesion y deja de dar acceso")
    void logoutCierraSesion() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("operador", SoporteSeguridadTest.PASSWORD)))
                .andReturn();

        MockHttpSession sesion = (MockHttpSession) login.getRequest().getSession(false);

        mockMvc.perform(post("/api/auth/logout").with(csrf()).session(sesion))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/me").session(sesion))
                .andExpect(status().isUnauthorized());
    }
}
