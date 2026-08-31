package com.inventario.movimiento.dto;

/**
 * US-09: how many SKUs have been counted and how many are still pending, so the
 * count can be done shelf by shelf without losing track.
 */
public record ProgresoConteo(long contados, long pendientes) {

    public long total() {
        return contados + pendientes;
    }
}
