package com.inventario.catalogo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * One row of the catalogue. A producto without variants still has exactly one
 * of these, with both variant fields null: the SKU is what carries the UPC and
 * what movements point at.
 */
public record CrearSkuRequest(
        @NotBlank(message = "El SKU es obligatorio")
        @Size(max = 60, message = "El SKU no puede pasar de 60 caracteres")
        String sku,

        @Size(max = 20, message = "El UPC no puede pasar de 20 caracteres")
        String upc,

        @Size(max = 60, message = "El nombre de la variante no puede pasar de 60 caracteres")
        String varianteNombre,

        @Size(max = 120, message = "El valor de la variante no puede pasar de 120 caracteres")
        String varianteValor) {

    public boolean esVariante() {
        return varianteValor != null && !varianteValor.isBlank();
    }
}
