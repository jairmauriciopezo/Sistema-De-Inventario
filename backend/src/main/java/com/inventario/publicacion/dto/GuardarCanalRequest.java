package com.inventario.publicacion.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * US-20: el tope por defecto del canal. Null significa "sin tope": se ofrece
 * todo el disponible, que no es lo mismo que cero.
 */
public record GuardarCanalRequest(
        @Min(value = 0, message = "El tope no puede ser negativo")
        Integer topePorDefecto,

        @NotNull(message = "Indica la comisión del canal")
        @DecimalMin(value = "0.00", message = "La comisión no puede ser negativa")
        @DecimalMax(value = "100.00", message = "La comisión no puede pasar de 100")
        BigDecimal comisionPorcentaje,

        @NotNull(message = "Indica si el canal está activo")
        Boolean activo) {
}
