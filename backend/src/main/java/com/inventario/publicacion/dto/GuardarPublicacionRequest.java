package com.inventario.publicacion.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * US-20 y US-23. Todos los campos son opcionales porque cada uno significa algo
 * distinto cuando falta: un tope nulo hereda el del canal, una reserva nula deja
 * la que había, y un código externo nulo es "todavía sin asignar", que US-23
 * trata como un estado real y reportable.
 */
public record GuardarPublicacionRequest(
        @Min(value = 0, message = "El tope no puede ser negativo")
        Integer tope,

        @Min(value = 0, message = "La reserva no puede ser negativa")
        Integer reserva,

        @DecimalMin(value = "0.00", message = "El precio no puede ser negativo")
        BigDecimal precio,

        @Size(max = 120, message = "El código externo no puede pasar de 120 caracteres")
        String skuExterno,

        Boolean activo) {
}
