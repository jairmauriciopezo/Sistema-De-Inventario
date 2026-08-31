package com.inventario.catalogo.dto;

import com.inventario.catalogo.Sku;

import java.util.UUID;

public record SkuResponse(
        UUID id,
        String sku,
        String upc,
        String varianteNombre,
        String varianteValor,
        boolean activo) {

    public static SkuResponse de(Sku sku) {
        return new SkuResponse(sku.getId(), sku.getSku(), sku.getUpc(),
                sku.getVarianteNombre(), sku.getVarianteValor(), sku.isActivo());
    }
}
