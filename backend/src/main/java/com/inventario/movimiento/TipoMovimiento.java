package com.inventario.movimiento;

/**
 * E1-E4 movement types. The four motives of US-15 are types rather than a
 * separate column, so "filter movements by motive" is an indexed filter on
 * tipo and no two fields can contradict each other.
 *
 * <p>E5/E6 will add SALIDA_VENTA_CANAL and ENTRADA_DEVOLUCION_CANAL together
 * with the migration that widens the CHECK constraint. Migrations are never
 * edited once applied.
 */
public enum TipoMovimiento {

    /** US-09. At most one live row per SKU; may be zero for a counted empty shelf. */
    INVENTARIO_INICIAL(Signo.NO_NEGATIVO),

    /** US-08. The difference between what was counted and what was recorded. */
    AJUSTE_CONTEO(Signo.CUALQUIERA),

    /** US-12. One per line of a confirmed documento. */
    ENTRADA_COMPRA(Signo.POSITIVO),

    /** US-18. Goods coming back from a loan. */
    ENTRADA_DEVOLUCION_PRESTAMO(Signo.POSITIVO),

    /** US-15, US-16. */
    SALIDA_VENTA_PRESENCIAL(Signo.NEGATIVO),

    /** US-15, US-17. */
    SALIDA_PRESTAMO(Signo.NEGATIVO),

    /** US-15. Shrinkage or damage. */
    SALIDA_MERMA(Signo.NEGATIVO),

    /** US-15. */
    SALIDA_USO_INTERNO(Signo.NEGATIVO);

    /** Mirrors ck_movimiento_cantidad_signo in V6. */
    public enum Signo {
        POSITIVO,
        NEGATIVO,
        NO_NEGATIVO,
        CUALQUIERA
    }

    private final Signo signo;

    TipoMovimiento(Signo signo) {
        this.signo = signo;
    }

    public Signo signo() {
        return signo;
    }
}
