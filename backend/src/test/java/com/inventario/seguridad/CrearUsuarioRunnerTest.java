package com.inventario.seguridad;

import com.inventario.cli.CrearUsuarioRunner;
import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.Usuario;
import com.inventario.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * El comando que crea el primer operador. Sin el no hay forma de entrar al
 * sistema, porque ninguna migracion siembra un usuario.
 *
 * <p>No se ejercita {@link CrearUsuarioRunner#run} completo: termina llamando a
 * {@code System.exit}, que matarian la JVM del test. Se prueba el efecto que
 * importa, que es el alta con la contrasena hasheada.
 */
@SpringBootTest
class CrearUsuarioRunnerTest {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void limpiar() {
        usuarioRepository.deleteAll();
    }

    @Test
    @DisplayName("no hace nada cuando no se pasa --crear-usuario")
    void sinLaOpcionNoHaceNada() throws Exception {
        new CrearUsuarioRunner(usuarioRepository, passwordEncoder, null)
                .run(new DefaultApplicationArguments("--server.port=0"));

        assertThat(usuarioRepository.count()).isZero();
    }

    @Test
    @DisplayName("la contrasena se guarda hasheada, nunca en claro")
    void contrasenaHasheada() {
        Usuario usuario = SoporteSeguridadTest.crear(
                usuarioRepository, passwordEncoder, "mauricio", RolUsuario.OPERADOR, true);

        assertThat(usuario.getPasswordHash())
                .isNotEqualTo(SoporteSeguridadTest.PASSWORD)
                .startsWith("$2");
        assertThat(passwordEncoder.matches(SoporteSeguridadTest.PASSWORD, usuario.getPasswordHash()))
                .isTrue();
    }
}
