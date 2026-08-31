package com.inventario.seguridad;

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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US-35, criterios 2 y 3: existen los roles operador y consultor con permisos
 * diferenciados, y solo el rol operador genera movimientos de inventario.
 *
 * <p>Los endpoints de movimiento llegan con US-06. Lo que se prueba aqui es el
 * mecanismo que los va a proteger, contra un {@code @PreAuthorize} real.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SoporteSeguridadTest.class)
class RolesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private com.inventario.LimpiezaDeDatos limpieza;

    @BeforeEach
    void sembrar() {
        // No @Transactional on this class: the login flow reads the usuario in
        // its own transaction, so the fixtures have to be really committed.
        limpieza.todo();
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "operador", RolUsuario.OPERADOR, true);
        SoporteSeguridadTest.crear(usuarioRepository, passwordEncoder, "consultor", RolUsuario.CONSULTOR, true);
    }

    private MockHttpSession iniciarSesion(String username) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}"
                                .formatted(username, SoporteSeguridadTest.PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    @Test
    @DisplayName("el operador entra al recurso restringido a su rol")
    void operadorAccede() throws Exception {
        mockMvc.perform(get("/api/pruebas/solo-operador").session(iniciarSesion("operador")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("el consultor recibe 403 en el recurso de operador, no 401")
    void consultorRechazado() throws Exception {
        // 403 y no 401: el consultor esta autenticado, lo que le falta es el rol.
        mockMvc.perform(get("/api/pruebas/solo-operador").session(iniciarSesion("consultor")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("el consultor si accede a lo que solo exige estar autenticado")
    void consultorAccedeALoComun() throws Exception {
        mockMvc.perform(get("/api/pruebas/cualquier-autenticado").session(iniciarSesion("consultor")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("sin sesion el recurso de operador responde 401")
    void sinSesion() throws Exception {
        mockMvc.perform(get("/api/pruebas/solo-operador"))
                .andExpect(status().isUnauthorized());
    }
}
