package com.inventario.movimiento;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * US-10: the weighted average cost of a SKU.
 *
 * <p>Pure arithmetic, deliberately with no repository and no entity: this is
 * the rule the whole valuation rests on, and it has to be readable and testable
 * on its own.
 *
 * <p>The average is never stored on the SKU. Each movement records the average
 * that resulted from applying it, for the same reason stock is not stored: the
 * current cost is the one carried by the latest movement, and "the history
 * shows the evolution of the cost" comes for free.
 */
public final class CostoPromedio {

    /** Money. Rule from CLAUDE.md: NUMERIC(12,2), never a float. */
    public static final int ESCALA = 2;

    private CostoPromedio() {
    }

    /**
     * The average after units come in at a known cost.
     *
     * <pre>
     * nuevo = (stock_previo * promedio_previo + cantidad * costo) / (stock_previo + cantidad)
     * </pre>
     *
     * <p>{@code cantidad} may be negative: that is how the annulment of an entry
     * backs out exactly what that entry put in, using the original's own cost.
     *
     * @param stockPrevio    stock before this movement
     * @param promedioPrevio average before it, or null if the SKU never had one
     * @param cantidad       signed units this movement adds
     * @param costo          cost per unit of this movement
     */
    public static BigDecimal alEntrar(long stockPrevio,
                                      BigDecimal promedioPrevio,
                                      long cantidad,
                                      BigDecimal costo) {
        if (costo == null) {
            // Nothing to weigh in. Movements written before US-10 asked for a
            // cost are in this state and must not move the average.
            return promedioPrevio;
        }

        long stockResultante = stockPrevio + cantidad;
        if (stockResultante <= 0) {
            // The shelf ends empty (or the annulment leaves it empty). There is
            // no quantity left to average over, so the last known cost stands
            // rather than becoming a division by zero or a fake zero.
            return promedioPrevio;
        }

        // Stock that entered without a cost carries no value to weigh: treating
        // it as zero would drag the average down with a number nobody stated.
        // Only the units whose cost is known take part.
        long stockValorizado = promedioPrevio == null ? 0 : stockPrevio;
        BigDecimal valorPrevio = promedioPrevio == null
                ? BigDecimal.ZERO
                : promedioPrevio.multiply(BigDecimal.valueOf(stockPrevio));

        BigDecimal valorEntrante = costo.multiply(BigDecimal.valueOf(cantidad));
        long unidadesValorizadas = stockValorizado + cantidad;
        if (unidadesValorizadas <= 0) {
            return promedioPrevio;
        }

        return valorPrevio.add(valorEntrante)
                .divide(BigDecimal.valueOf(unidadesValorizadas), ESCALA, RoundingMode.HALF_UP);
    }
}
