package com.inventario.prestamo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** US-17: se puede crear un tercero desde la misma pantalla del préstamo. */
public record GuardarTerceroRequest(
        @NotBlank(message = "Escribe el nombre")
        @Size(max = 200, message = "El nombre no puede pasar de 200 caracteres")
        String nombre,

        @Size(max = 20, message = "El documento no puede pasar de 20 caracteres")
        String documentoIdentidad,

        @Size(max = 30, message = "El teléfono no puede pasar de 30 caracteres")
        String telefono) {
}
