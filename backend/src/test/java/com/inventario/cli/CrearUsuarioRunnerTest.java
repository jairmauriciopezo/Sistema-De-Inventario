package com.inventario.cli;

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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * El comando que crea el primer operador. Sin el no hay forma de entrar al
 * sistema, porque ninguna migracion siembra un usuario.
 *
 * <p>Se ejercita {@code crear} y no {@code run}: este ultimo termina en
 * {@code System.exit}, que mataria la JVM del test. La clase no lleva
 * {@code @Transactional} a proposito, para que los save() confirmen de verdad,
 * igual que en la corrida real del comando.
 */
@SpringBootTest
class CrearUsuarioRunnerTest {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private com.inventario.LimpiezaDeDatos limpieza;

    @BeforeEach
    void preparar() {
        limpieza.todo();
    }

    private CrearUsuarioRunner runnerCon(String password) {
        return new CrearUsuarioRunner(usuarioRepository, passwordEncoder, null, () -> password);
    }

    private DefaultApplicationArguments args(String username, String rol) {
        return new DefaultApplicationArguments(
                "--crear-usuario", "--username=" + username, "--nombre=Persona", "--rol=" + rol);
    }

    @Test
    @DisplayName("no hace nada cuando no se pasa --crear-usuario")
    void sinLaOpcionNoHaceNada() throws Exception {
        runnerCon("clave-de-prueba").run(new DefaultApplicationArguments("--server.port=0"));

        assertThat(usuarioRepository.count()).isZero();
    }

    @Test
    @DisplayName("crea el usuario con la contrasena hasheada, nunca en claro")
    void creaConHash() throws Exception {
        runnerCon("clave-de-prueba").crear(args("mauricio", "OPERADOR"));

        Usuario creado = usuarioRepository.buscarPorUsername("mauricio").orElseThrow();
        assertThat(creado.getRol()).isEqualTo(RolUsuario.OPERADOR);
        assertThat(creado.isActivo()).isTrue();
        assertThat(creado.getPasswordHash()).isNotEqualTo("clave-de-prueba").startsWith("$2");
        assertThat(passwordEncoder.matches("clave-de-prueba", creado.getPasswordHash())).isTrue();
    }

    @Test
    @DisplayName("rechaza un username repetido sin importar mayusculas")
    void rechazaDuplicado() throws Exception {
        runnerCon("clave-de-prueba").crear(args("mauricio", "OPERADOR"));

        assertThatThrownBy(() -> runnerCon("clave-de-prueba").crear(args("MAURICIO", "CONSULTOR")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Ya existe");

        assertThat(usuarioRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza un rol que no existe")
    void rechazaRolInvalido() {
        assertThatThrownBy(() -> runnerCon("clave-de-prueba").crear(args("nuevo", "ADMIN")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Rol inválido");

        assertThat(usuarioRepository.count()).isZero();
    }

    @Test
    @DisplayName("rechaza una contrasena demasiado corta")
    void rechazaPasswordCorta() {
        assertThatThrownBy(() -> runnerCon("corta").crear(args("nuevo", "OPERADOR")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("al menos 8");

        assertThat(usuarioRepository.count()).isZero();
    }
}
