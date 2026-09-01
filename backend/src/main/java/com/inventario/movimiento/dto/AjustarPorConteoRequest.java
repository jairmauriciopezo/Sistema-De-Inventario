package com.inventario.movimiento.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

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
        String motivo,

        /**
         * US-10: only needed when the count finds MORE than the system has,
         * and the sign is not known until the difference is computed here. The
         * screen knows the recorded stock and asks for it up front; the service
         * is what refuses if it arrives missing.
         */
        @DecimalMin(value = "0.00", message = "El costo no puede ser negativo")
        BigDecimal costoUnitario) {
}
