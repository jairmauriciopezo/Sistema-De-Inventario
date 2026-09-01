package com.inventario.publicacion;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Regla 4, aislada: publicado = min(tope, stock - reserva). */
class CantidadPublicadaTest {

    @Test
    @DisplayName("sin tope se ofrece todo lo disponible")
    void sinTope() {
        assertThat(CantidadPublicada.calcular(null, 12, 0)).isEqualTo(12);
    }

    @Test
    @DisplayName("el tope es un techo, nunca un piso")
    void elTopeEsTecho() {
        // Con 12 en el estante y tope 5 se publican 5...
        assertThat(CantidadPublicada.calcular(5, 12, 0)).isEqualTo(5);
        // ...pero con 3 en el estante y tope 5 se publican 3, no 5.
        assertThat(CantidadPublicada.calcular(5, 3, 0)).isEqualTo(3);
    }

    @Test
    @DisplayName("la reserva se descuenta del stock real")
    void laReserva() {
        assertThat(CantidadPublicada.calcular(100, 12, 4)).isEqualTo(8);
        assertThat(CantidadPublicada.calcular(null, 12, 12)).isZero();
    }

    @Test
    @DisplayName("nunca se publica un número negativo")
    void nuncaNegativo() {
        // La reserva puede pasar al stock si algo salió después de fijarla.
        assertThat(CantidadPublicada.calcular(null, 2, 5)).isZero();
        assertThat(CantidadPublicada.calcular(10, -3, 0)).isZero();
    }

    @Test
    @DisplayName("el tope propio del SKU manda sobre el del canal")
    void topeEfectivo() {
        assertThat(CantidadPublicada.topeEfectivo(3, 10)).isEqualTo(3);
        // Sin tope propio hereda el del canal (US-20).
        assertThat(CantidadPublicada.topeEfectivo(null, 10)).isEqualTo(10);
        assertThat(CantidadPublicada.topeEfectivo(null, null)).isNull();
        // Cero es un tope, no una ausencia: no publicar nada es una decisión.
        assertThat(CantidadPublicada.topeEfectivo(0, 10)).isZero();
    }
}
