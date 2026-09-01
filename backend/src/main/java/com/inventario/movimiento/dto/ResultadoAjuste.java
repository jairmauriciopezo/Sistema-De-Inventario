package com.inventario.movimiento.dto;

import com.inventario.catalogo.dto.MovimientoResponse;

/**
 * US-08: what the count changed.
 *
 * <p>{@code movimiento} is null when the count matched what was recorded --
 * the story is explicit that no movement is generated then, and saying so is
 * better than pretending something happened.
 */
public record ResultadoAjuste(
        long stockAnterior,
        int cantidadContada,
        int diferencia,
        long stockResultante,
        MovimientoResponse movimiento) {

    public boolean huboDiferencia() {
        return movimiento != null;
    }
}
