package com.inventario.catalogo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Editing a producto does not touch its SKUs: adding a variant is its own
 * operation and removing one would orphan movements.
 */
public record ActualizarProductoRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 200, message = "El nombre no puede pasar de 200 caracteres")
        String nombre,

        @Size(max = 120, message = "La marca no puede pasar de 120 caracteres")
        String marca,

        boolean activo) {
}
