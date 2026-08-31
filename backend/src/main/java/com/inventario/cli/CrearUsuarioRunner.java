package com.inventario.cli;

import com.inventario.usuario.RolUsuario;
import com.inventario.usuario.Usuario;
import com.inventario.usuario.UsuarioRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Creates a usuario from the command line. This is how the first OPERADOR gets
 * in: seeding one from a Flyway migration would bake a known password hash into
 * a versioned, immutable file.
 *
 * <pre>
 * docker compose run --rm backend \
 *     java -jar /app/app.jar --crear-usuario \
 *         --username=mauricio --nombre="Mauricio Pezo" --rol=OPERADOR
 * </pre>
 *
 * The password is read from the terminal, or from the USUARIO_PASSWORD
 * environment variable when there is no terminal. It is never taken from a
 * command-line argument, which would leave it in the shell history and in the
 * output of {@code ps}.
 */
@Component
public class CrearUsuarioRunner implements ApplicationRunner {

    private static final String OPCION = "crear-usuario";
    private static final int LARGO_MINIMO_PASSWORD = 8;

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final ConfigurableApplicationContext contexto;
    private final LectorPassword lectorPassword;

    public CrearUsuarioRunner(UsuarioRepository usuarioRepository,
                              PasswordEncoder passwordEncoder,
                              ConfigurableApplicationContext contexto,
                              LectorPassword lectorPassword) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.contexto = contexto;
        this.lectorPassword = lectorPassword;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        // Deliberately NOT @Transactional: this method ends in System.exit, and
        // a transaction opened here would be killed before committing --  the
        // command would report success and save nothing. The write commits on
        // its own inside the repository's save().
        if (!args.containsOption(OPCION)) {
            return;
        }

        int codigoSalida = 0;
        try {
            crear(args);
            System.out.println("Usuario creado.");
        } catch (IllegalArgumentException ex) {
            System.err.println("Error: " + ex.getMessage());
            System.err.println("Uso: --crear-usuario --username=<u> --nombre=<n> --rol=OPERADOR|CONSULTOR");
            codigoSalida = 1;
        }

        // The application exists only to run this command; do not keep serving.
        final int codigo = codigoSalida;
        System.exit(SpringApplication.exit(contexto, (ExitCodeGenerator) () -> codigo));
    }

    // Package-private so the tests can exercise the real creation path without
    // going through run(), which ends the JVM.
    void crear(ApplicationArguments args) throws IOException {
        String username = requerido(args, "username");
        String nombre = requerido(args, "nombre");
        RolUsuario rol = leerRol(requerido(args, "rol"));

        if (usuarioRepository.buscarPorUsername(username).isPresent()) {
            throw new IllegalArgumentException("Ya existe un usuario con username '" + username + "'");
        }

        String password = lectorPassword.leer();
        if (password.length() < LARGO_MINIMO_PASSWORD) {
            throw new IllegalArgumentException(
                    "La contraseña debe tener al menos " + LARGO_MINIMO_PASSWORD + " caracteres");
        }

        Usuario usuario = new Usuario();
        usuario.setUsername(username);
        usuario.setNombre(nombre);
        usuario.setRol(rol);
        usuario.setPasswordHash(passwordEncoder.encode(password));
        usuario.setActivo(true);
        usuarioRepository.save(usuario);
    }

    private String requerido(ApplicationArguments args, String nombre) {
        List<String> valores = args.getOptionValues(nombre);
        if (valores == null || valores.isEmpty() || valores.getFirst().isBlank()) {
            throw new IllegalArgumentException("Falta --" + nombre);
        }
        return valores.getFirst().trim();
    }

    private RolUsuario leerRol(String valor) {
        try {
            return RolUsuario.valueOf(valor.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Rol inválido: '" + valor + "'. Use OPERADOR o CONSULTOR");
        }
    }

}
