package com.inventario.cli;

import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Reads the password from the terminal, falling back to the USUARIO_PASSWORD
 * environment variable and then to stdin. It is never taken from a command-line
 * argument: that would leave it in the shell history and in the output of ps.
 */
@Component
public class LectorPasswordConsola implements LectorPassword {

    @Override
    public String leer() throws IOException {
        Console consola = System.console();
        if (consola != null) {
            char[] leida = consola.readPassword("Contraseña: ");
            if (leida == null || leida.length == 0) {
                throw new IllegalArgumentException("Contraseña vacía");
            }
            return new String(leida);
        }

        String desdeEntorno = System.getenv("USUARIO_PASSWORD");
        if (desdeEntorno != null && !desdeEntorno.isBlank()) {
            return desdeEntorno;
        }

        try (BufferedReader lector = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            String linea = lector.readLine();
            if (linea == null || linea.isBlank()) {
                throw new IllegalArgumentException(
                        "No se pudo leer la contraseña. Defina USUARIO_PASSWORD o use una terminal");
            }
            return linea.trim();
        }
    }
}
