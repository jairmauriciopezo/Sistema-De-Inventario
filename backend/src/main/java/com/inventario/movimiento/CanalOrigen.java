package com.inventario.movimiento;

/**
 * Where a movement came from. Deliberately an enum stored as a plain value and
 * not a foreign key to {@code canal}: the origin of a ledger entry is an
 * immutable historical fact, and editing a configuration row must never be able
 * to rewrite it. INTERNO and PRESENCIAL are not sales channels anyway.
 */
public enum CanalOrigen {
    /** Entries, counts, manual exits, loans. */
    INTERNO,
    /** US-16: over-the-counter sale. */
    PRESENCIAL,
    WEB,
    FALABELLA,
    RIPLEY
}
