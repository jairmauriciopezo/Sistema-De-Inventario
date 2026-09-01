package com.inventario.compras.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** US-13: "la corrección reemplaza la relación anterior". */
public record GuardarMapeoRequest(
        @NotBlank(message = "Escribe el código del proveedor")
        @Size(max = 60, message = "El código no puede pasar de 60 caracteres")
        String codigoProveedor,

        @NotNull(message = "Elige el SKU al que equivale")
        UUID skuId) {
}
