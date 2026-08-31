package com.inventario.prestamo;

/** US-18: the three mutually exclusive ways a loan is settled. */
public enum TipoCierrePrestamo {
    /** The same SKU comes back; the operator picks sellable or written off. */
    DEVOLUCION_MISMO,
    /** A different SKU is handed over instead, entered at its own cost. */
    ENTREGA_OTRO,
    /** No goods return; the loan is reclassified as a sale for the amount paid. */
    PAGO_EFECTIVO
}
