package com.inventario.prestamo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * US-17: "el préstamo exige seleccionar un tercero de la lista registrada" y
 * "se puede crear un tercero nuevo desde la misma pantalla".
 *
 * <p>De ahí los dos campos: se manda uno o el otro, nunca los dos ni ninguno.
 */
public record RegistrarPrestamoRequest(
        UUID terceroId,

        @Valid
        GuardarTerceroRequest terceroNuevo,

        @NotNull(message = "Elige el SKU que se presta")
        UUID skuId,

        @NotNull(message = "Indica la cantidad")
        @Min(value = 1, message = "La cantidad debe ser al menos 1")
        Integer cantidad) {
}
