package com.inventario.prestamo.dto;

import com.inventario.prestamo.DestinoDevolucion;
import com.inventario.prestamo.TipoCierrePrestamo;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * US-18: las tres formas de cerrar. Qué campos hacen falta depende del tipo, y
 * el servicio lo valida antes de escribir nada; la base lo vuelve a exigir con
 * el CHECK de V4.
 */
public record CerrarPrestamoRequest(
        @NotNull(message = "Elige cómo se cierra el préstamo")
        TipoCierrePrestamo tipoCierre,

        @NotNull(message = "Indica la cantidad que se cierra")
        @Min(value = 1, message = "La cantidad debe ser al menos 1")
        Integer cantidad,

        /** DEVOLUCION_MISMO: si vuelve como vendible o como merma. */
        DestinoDevolucion destino,

        /** ENTREGA_OTRO: el SKU recibido a cambio y su costo. */
        UUID skuRecibidoId,

        @DecimalMin(value = "0.00", message = "El costo no puede ser negativo")
        BigDecimal costoRecibido,

        /** PAGO_EFECTIVO: lo cobrado. */
        @DecimalMin(value = "0.00", message = "El monto no puede ser negativo")
        BigDecimal montoPagado) {
}
