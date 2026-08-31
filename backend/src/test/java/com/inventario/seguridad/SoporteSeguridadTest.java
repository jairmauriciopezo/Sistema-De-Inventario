package com.inventario.seguridad;

import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.Usuario;
import com.inventario.usuario.UsuarioRepository;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test-only fixtures.
 *
 * <p>The controller below exists so the rol separation of US-35 can be proven
 * against a real {@code @PreAuthorize} guard. No production endpoint is
 * invented for it: the movement endpoints that will actually carry this
 * annotation arrive with US-06.
 */
@TestConfiguration
public class SoporteSeguridadTest {

    public static final String PASSWORD = "contrasena-de-prueba";

    @RestController
    public static class RecursoSoloOperador {

        @GetMapping("/api/pruebas/solo-operador")
        @PreAuthorize("hasRole('OPERADOR')")
        public String soloOperador() {
            return "ok";
        }

        @GetMapping("/api/pruebas/cualquier-autenticado")
        public String cualquiera() {
            return "ok";
        }
    }

    public static Usuario crear(UsuarioRepository repositorio, PasswordEncoder encoder,
                                String username, RolUsuario rol, boolean activo) {
        Usuario usuario = new Usuario();
        usuario.setUsername(username);
        usuario.setNombre("Usuario " + username);
        usuario.setRol(rol);
        usuario.setPasswordHash(encoder.encode(PASSWORD));
        usuario.setActivo(activo);
        return repositorio.save(usuario);
    }
}
