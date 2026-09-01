package com.inventario.compras.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * US-12. The motive is required for the same reason US-07 requires it on any
 * annulment: a reversal without a reason is unreadable a month later.
 */
public record AnularDocumentoRequest(
        @NotBlank(message = "Escribe el motivo de la anulación")
        @Size(max = 500, message = "El motivo no puede pasar de 500 caracteres")
        String motivo) {
}
