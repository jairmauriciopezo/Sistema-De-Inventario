package com.inventario.catalogo.dto;

import com.inventario.catalogo.Sku;

import java.util.UUID;

/**
 * A flat SKU row for pickers. US-11 needs to choose a SKU per line, and the
 * producto-shaped listing of US-04 makes that two clicks deep.
 */
public record SkuBusquedaResponse(
        UUID id,
        String sku,
        String upc,
        String producto,
        String variante,
        boolean activo) {

    public static SkuBusquedaResponse de(Sku sku) {
        return new SkuBusquedaResponse(
                sku.getId(), sku.getSku(), sku.getUpc(),
                sku.getProducto().getNombre(),
                sku.getVarianteValor() == null
                        ? null
                        : sku.getVarianteNombre() + ": " + sku.getVarianteValor(),
                sku.isActivo());
    }
}
