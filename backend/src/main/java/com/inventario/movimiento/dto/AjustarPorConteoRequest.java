package com.inventario.movimiento.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * US-08. The operator sends what they counted, never the difference: computing
 * it here is what the story asks the system to do, and the stock may have moved
 * between the shelf being counted and the form being sent.
 */
public record AjustarPorConteoRequest(
        @NotNull(message = "Indica la cantidad contada")
        @Min(value = 0, message = "La cantidad contada no puede ser negativa")
        Integer cantidadContada,

        @NotBlank(message = "Escribe el motivo del ajuste")
        @Size(max = 500, message = "El motivo no puede pasar de 500 caracteres")
        String motivo) {
}
