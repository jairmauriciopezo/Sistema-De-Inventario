package com.inventario.catalogo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CrearProductoRequest(
        @NotBlank(message = "El codigo del producto es obligatorio")
        @Size(max = 60, message = "El codigo no puede pasar de 60 caracteres")
        String codigo,

        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 200, message = "El nombre no puede pasar de 200 caracteres")
        String nombre,

        @Size(max = 120, message = "La marca no puede pasar de 120 caracteres")
        String marca,

        @NotEmpty(message = "Agrega al menos un SKU")
        @Valid
        List<CrearSkuRequest> skus) {
}
