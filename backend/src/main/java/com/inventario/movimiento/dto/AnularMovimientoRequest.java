package com.inventario.movimiento.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** US-07: "La anulación exige un motivo escrito". */
public record AnularMovimientoRequest(
        @NotBlank(message = "Escribe el motivo de la anulación")
        @Size(max = 500, message = "El motivo no puede pasar de 500 caracteres")
        String motivo) {
}
