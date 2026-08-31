package com.inventario.seguridad.dto;

import jakarta.validation.constraints.NotBlank;

/** US-35: access demands a username and a password. Validated on the backend. */
public record CredencialesRequest(
        @NotBlank String username,
        @NotBlank String password) {
}
