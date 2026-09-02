package com.inventario.envio;

/**
 * The platform did not take the update. The message is written for the person
 * who will read it in the panel, not for a log grep.
 */
public class EnvioFallido extends RuntimeException {

    public EnvioFallido(String mensaje) {
        super(mensaje);
    }

    public EnvioFallido(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
