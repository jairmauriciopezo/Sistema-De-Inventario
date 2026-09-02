package com.inventario.publicacion;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** US-25: margen = precio − comisión − costo promedio. */
class MargenTest {

    private static BigDecimal soles(String valor) {
        return new BigDecimal(valor);
    }

    @Test
    @DisplayName("la comisión es un porcentaje del precio")
    void comision() {
        assertThat(Margen.comision(soles("100.00"), soles("12.50")))
                .isEqualByComparingTo("12.50");
        assertThat(Margen.comision(soles("89.90"), soles("18.00")))
                .isEqualByComparingTo("16.18");
    }

    @Test
    @DisplayName("el margen descuenta la comisión y el costo")
    void margen() {
        // 100 de precio, 12.5% de comisión, 40 de costo: quedan 47.50.
        assertThat(Margen.calcular(soles("100.00"), soles("12.50"), soles("40.00")))
                .isEqualByComparingTo("47.50");
    }

    @Test
    @DisplayName("un margen negativo se calcula igual: es el dato que hay que ver")
    void margenNegativo() {
        // Vender a 40 lo que costó 40, pagando comisión, es perder.
        assertThat(Margen.calcular(soles("40.00"), soles("15.00"), soles("40.00")))
                .isEqualByComparingTo("-6.00");
    }

    @Test
    @DisplayName("sin comisión el margen es precio menos costo")
    void sinComision() {
        assertThat(Margen.calcular(soles("100.00"), BigDecimal.ZERO, soles("40.00")))
                .isEqualByComparingTo("60.00");
    }

    @Test
    @DisplayName("falta un dato y el margen es nulo, no cero")
    void faltaUnDato() {
        // Un SKU sin precio en un canal, o sin costo promedio todavía, no tiene
        // margen. Mostrar cero invitaría a decidir sobre un número inventado.
        assertThat(Margen.calcular(null, soles("12.50"), soles("40.00"))).isNull();
        assertThat(Margen.calcular(soles("100.00"), soles("12.50"), null)).isNull();
        assertThat(Margen.comision(null, soles("12.50"))).isNull();
    }

    @Test
    @DisplayName("redondea a dos decimales, como todo importe del sistema")
    void redondeo() {
        // 89.90 × 18% = 16.182 → 16.18
        assertThat(Margen.calcular(soles("89.90"), soles("18.00"), soles("40.00")).scale())
                .isEqualTo(2);
        assertThat(Margen.calcular(soles("89.90"), soles("18.00"), soles("40.00")))
                .isEqualByComparingTo("33.72");
    }
}
