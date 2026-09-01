package com.inventario.compras.dto;

import com.inventario.compras.MapeoCodigoProveedor;

import java.util.UUID;

/** US-13: one saved equivalence between a supplier's code and a SKU. */
public record MapeoResponse(
        UUID id,
        String codigoProveedor,
        UUID skuId,
        String sku,
        String producto,
        String variante) {

    public static MapeoResponse de(MapeoCodigoProveedor mapeo) {
        var sku = mapeo.getSku();
        return new MapeoResponse(
                mapeo.getId(),
                mapeo.getCodigoProveedor(),
                sku.getId(),
                sku.getSku(),
                sku.getProducto().getNombre(),
                sku.getVarianteValor());
    }
}
