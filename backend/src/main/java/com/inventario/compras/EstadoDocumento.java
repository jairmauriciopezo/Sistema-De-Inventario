package com.inventario.compras;

/**
 * US-11 draft, US-12 confirm and void. A documento in BORRADOR does not touch
 * stock; confirming it emits one entry movement per line.
 */
public enum EstadoDocumento {
    BORRADOR,
    CONFIRMADO,
    ANULADO
}
