package com.inventario.publicacion.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * US-24: precio y cantidad de los tres canales desde una sola pantalla.
 *
 * <p>Viajan solo los canales que el operador tocó. Mandar los tres siempre
 * pisaría con el valor de la pantalla un precio que otra persona acabe de
 * cambiar en un canal que este operador ni miró.
 */
public record GuardarCanalesRequest(
        @NotEmpty(message = "No hay ningún canal para guardar")
        @Valid
        List<CanalEditado> canales,

        /**
         * Regla 4: nunca se publica más que el stock real sin confirmación
         * explícita. Sin esto, una cantidad mayor al stock se rechaza y la
         * pantalla explica por qué.
         */
        boolean confirmaSobreStock) {

    public record CanalEditado(
            @NotNull(message = "Falta el canal")
            UUID canalId,

            /** US-24: editarla actualiza el tope de ese canal para ese SKU. */
            @Min(value = 0, message = "La cantidad no puede ser negativa")
            Integer cantidad,

            @DecimalMin(value = "0.00", message = "El precio no puede ser negativo")
            BigDecimal precio) {
    }
}
