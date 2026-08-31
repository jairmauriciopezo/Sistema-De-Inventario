package com.inventario.common;

/**
 * A request that clashes with a rule the catalogue guarantees: a repeated SKU,
 * a repeated variant, deleting a producto that already has movements. Maps to
 * 409, because the request is well formed and it is the current state that
 * refuses it.
 */
public class ConflictoDeCatalogo extends RuntimeException {

    public ConflictoDeCatalogo(String mensaje) {
        super(mensaje);
    }
}
