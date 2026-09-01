package com.inventario.compras.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** US-14: "se registra razón social y RUC". */
public record GuardarProveedorRequest(
        @NotBlank(message = "La razón social es obligatoria")
        @Size(max = 200, message = "La razón social no puede pasar de 200 caracteres")
        String razonSocial,

        @NotBlank(message = "El RUC es obligatorio")
        // Eleven digits is what a Peruvian RUC is. Rejecting the shape here
        // catches a typo before the unique index turns it into a duplicate.
        @Pattern(regexp = "\\d{11}", message = "El RUC son 11 dígitos")
        String ruc,

        boolean activo) {
}
