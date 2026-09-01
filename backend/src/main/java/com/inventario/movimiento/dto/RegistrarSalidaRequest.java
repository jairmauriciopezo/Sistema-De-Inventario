package com.inventario.movimiento.dto;

import com.inventario.movimiento.TipoMovimiento;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * US-15: "los motivos disponibles son venta presencial, préstamo a tercero,
 * merma o daño, uso interno", y el motivo es obligatorio.
 *
 * <p>El motivo ES el tipo, no una columna aparte: así filtrar los movimientos
 * por motivo es un filtro indexado sobre {@code tipo} y no hay dos campos que
 * puedan contradecirse. {@code nota} es texto libre y opcional -- pedirla
 * rompería las tres acciones que US-16 permite para una venta en mostrador.
 *
 * <p>La cantidad viaja positiva y el servicio le pone el signo: quien registra
 * una salida piensa en "salen 3", no en "menos 3".
 */
public record RegistrarSalidaRequest(
        @NotNull(message = "Elige el motivo de la salida")
        TipoMovimiento tipo,

        @NotNull(message = "Indica la cantidad")
        @Min(value = 1, message = "La cantidad debe ser al menos 1")
        Integer cantidad,

        @Size(max = 500, message = "La nota no puede pasar de 500 caracteres")
        String nota,

        @Size(max = 200, message = "La referencia no puede pasar de 200 caracteres")
        String referencia) {
}
