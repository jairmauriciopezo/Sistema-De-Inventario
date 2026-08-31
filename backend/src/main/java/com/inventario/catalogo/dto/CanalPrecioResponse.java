package com.inventario.catalogo.dto;

import java.math.BigDecimal;

/**
 * US-04: the price on each channel. Every configured channel is listed even
 * when the SKU has no publicacion row yet -- US-23 treats "no external code
 * yet" as a real, reportable state, and hiding the channel would hide it.
 */
public record CanalPrecioResponse(
        String canal,
        String nombre,
        BigDecimal precio,
        String skuExterno,
        boolean canalActivo) {
}
