package com.inventario.movimiento.dto;

import com.inventario.catalogo.dto.MovimientoResponse;
import com.inventario.publicacion.dto.CambioDePublicacion;

import java.util.List;

/**
 * US-15: lo que la salida dejó. El stock resultante viaja calculado porque la
 * pantalla acaba de cambiarlo y volver a pedirlo sería una segunda vuelta.
 */
public record ResultadoSalida(
        MovimientoResponse movimiento,
        long stockResultante,
        /** US-15: la evaluación de publicación que disparó la salida. */
        List<CambioDePublicacion> publicacion) {
}
