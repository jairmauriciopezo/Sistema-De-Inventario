package com.inventario.publicacion;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * US-25: lo que queda de una venta en un canal.
 *
 * <pre>
 * margen = precio - comisión - costo promedio
 * </pre>
 *
 * <p>Aritmética pura y aislada, como {@link CantidadPublicada} y el costo
 * promedio: es el número con el que se decide dónde conviene vender, y tiene que
 * poder leerse y probarse sin levantar nada.
 */
public final class Margen {

    /** Dinero. Regla de CLAUDE.md: NUMERIC(12,2), nunca un float. */
    public static final int ESCALA = 2;

    private Margen() {
    }

    /** Lo que la plataforma se queda: precio × comisión. */
    public static BigDecimal comision(BigDecimal precio, BigDecimal comisionPorcentaje) {
        if (precio == null || comisionPorcentaje == null) {
            return null;
        }
        return precio.multiply(comisionPorcentaje)
                .divide(BigDecimal.valueOf(100), ESCALA, RoundingMode.HALF_UP);
    }

    /**
     * Null cuando falta un dato, y no cero: un SKU sin precio en un canal o sin
     * costo promedio todavía no tiene margen, que es distinto de tener margen
     * cero. Mostrar cero invitaría a decidir sobre un número inventado.
     */
    public static BigDecimal calcular(BigDecimal precio,
                                      BigDecimal comisionPorcentaje,
                                      BigDecimal costoPromedio) {
        if (precio == null || costoPromedio == null) {
            return null;
        }
        BigDecimal comision = comision(precio, comisionPorcentaje);
        return precio
                .subtract(comision == null ? BigDecimal.ZERO : comision)
                .subtract(costoPromedio)
                .setScale(ESCALA, RoundingMode.HALF_UP);
    }
}
