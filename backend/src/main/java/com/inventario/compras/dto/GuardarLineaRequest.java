package com.inventario.compras.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * US-11: "cada línea indica SKU, cantidad y costo unitario".
 *
 * <p>{@code skuId} is nullable on purpose: US-12 forbids CONFIRMING a document
 * whose lines have no SKU, not drafting one. A guía that arrives with codes
 * nobody has matched yet still has to be typed in.
 */
public record GuardarLineaRequest(
        UUID skuId,

        @Size(max = 60, message = "El código del proveedor no puede pasar de 60 caracteres")
        String codigoProveedor,

        @Size(max = 500, message = "La descripción no puede pasar de 500 caracteres")
        String descripcionOriginal,

        @NotNull(message = "Indica la cantidad")
        @Min(value = 1, message = "La cantidad debe ser al menos 1")
        Integer cantidad,

        @NotNull(message = "Indica el costo unitario")
        @DecimalMin(value = "0.00", message = "El costo no puede ser negativo")
        BigDecimal costoUnitario) {
}
