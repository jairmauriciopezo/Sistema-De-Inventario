package com.inventario.movimiento.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * US-09. The date travels with the request because each SKU records its initial
 * inventory with its own date: the shelf was counted on Tuesday even if it is
 * typed in on Friday.
 */
public record RegistrarInventarioInicialRequest(
        @NotNull(message = "Indica la cantidad contada")
        // Zero is valid: a counted empty shelf is data, and it is what tells the
        // system this SKU is no longer pending.
        @Min(value = 0, message = "La cantidad contada no puede ser negativa")
        Integer cantidad,

        /**
         * US-10: what those units cost. Required whenever the count brings
         * units in -- the service refuses without it -- and meaningless on a
         * counted empty shelf, which is why the annotation cannot be @NotNull.
         */
        @DecimalMin(value = "0.00", message = "El costo no puede ser negativo")
        BigDecimal costoUnitario,

        /** Null means now. */
        OffsetDateTime ocurridoEn,

        String referencia) {
}
