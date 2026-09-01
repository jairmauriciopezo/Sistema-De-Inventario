package com.inventario.movimiento;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * US-10. The arithmetic on its own, with no database in the way: this is the
 * rule every margin in the system rests on.
 */
class CostoPromedioTest {

    private static BigDecimal soles(String valor) {
        return new BigDecimal(valor);
    }

    @Test
    @DisplayName("la primera compra fija el promedio en su propio costo")
    void primeraCompra() {
        assertThat(CostoPromedio.alEntrar(0, null, 10, soles("45.50")))
                .isEqualByComparingTo("45.50");
    }

    @Test
    @DisplayName("una segunda compra pondera por cantidad, no por precio")
    void segundaCompra() {
        // 10 a 40 y 10 a 60 dan 50; 30 a 40 y 10 a 60 dan 45.
        assertThat(CostoPromedio.alEntrar(10, soles("40.00"), 10, soles("60.00")))
                .isEqualByComparingTo("50.00");
        assertThat(CostoPromedio.alEntrar(30, soles("40.00"), 10, soles("60.00")))
                .isEqualByComparingTo("45.00");
    }

    @Test
    @DisplayName("redondea a dos decimales, como todo importe del sistema")
    void redondeo() {
        // (1*10.00 + 2*15.00) / 3 = 13.333...
        assertThat(CostoPromedio.alEntrar(1, soles("10.00"), 2, soles("15.00")))
                .isEqualByComparingTo("13.33");
        assertThat(CostoPromedio.alEntrar(1, soles("10.00"), 2, soles("15.00")).scale())
                .isEqualTo(2);
    }

    @Test
    @DisplayName("anular una compra deshace exactamente lo que esa compra aportó")
    void anularUnaCompra() {
        BigDecimal despuesDeComprar = CostoPromedio.alEntrar(10, soles("40.00"), 10, soles("60.00"));
        assertThat(despuesDeComprar).isEqualByComparingTo("50.00");

        // El inverso lleva el costo del original y una cantidad negativa.
        assertThat(CostoPromedio.alEntrar(20, despuesDeComprar, -10, soles("60.00")))
                .isEqualByComparingTo("40.00");
    }

    @Test
    @DisplayName("sin costo declarado el promedio no se mueve")
    void sinCosto() {
        assertThat(CostoPromedio.alEntrar(10, soles("40.00"), 5, null))
                .isEqualByComparingTo("40.00");
        assertThat(CostoPromedio.alEntrar(10, null, 5, null)).isNull();
    }

    @Test
    @DisplayName("el stock que entró sin costo no arrastra el promedio hacia abajo")
    void stockSinValorizar() {
        // 10 unidades sin costo conocido y 10 compradas a 50: el promedio es 50,
        // no 25. Valorizar en cero lo que nadie valorizó sería inventar un dato.
        assertThat(CostoPromedio.alEntrar(10, null, 10, soles("50.00")))
                .isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("si el estante queda vacío se conserva el último promedio conocido")
    void estanteVacio() {
        // Dividir entre cero no es una opción, y un cero sería mentira: no es
        // que el producto pase a no costar nada, es que no queda ninguno.
        assertThat(CostoPromedio.alEntrar(10, soles("40.00"), -10, soles("40.00")))
                .isEqualByComparingTo("40.00");
    }
}
