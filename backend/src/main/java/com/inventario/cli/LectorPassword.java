package com.inventario.cli;

import java.io.IOException;

/**
 * Where the create-user command gets the password from. A seam, so the reading
 * (terminal, environment, stdin) stays out of the creation logic and the tests
 * do not have to mutate the process environment.
 */
@FunctionalInterface
public interface LectorPassword {

    String leer() throws IOException;
}
