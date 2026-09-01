package com.inventario.catalogo.dto;

import com.inventario.catalogo.Sku;

import java.util.UUID;

/**
 * US-16: lo que la pantalla de venta muestra antes de confirmar -- foto, nombre
 * y stock disponible.
 *
 * <p>Es distinto de {@link SkuBusquedaResponse} porque ese es para elegir una
 * línea de documento, donde la foto y el stock no ayudan y el costo de traerlos
 * no se justifica.
 */
public record SkuVentaResponse(
        UUID id,
        String sku,
        String upc,
        String producto,
        String marca,
        String variante,
        /** La versión de 400px: la pantalla la muestra chica. */
        String fotoUrl,
        long stock) {

    public static SkuVentaResponse de(Sku sku, long stock) {
        return new SkuVentaResponse(
                sku.getId(),
                sku.getSku(),
                sku.getUpc(),
                sku.getProducto().getNombre(),
                sku.getProducto().getMarca(),
                sku.getVarianteValor() == null
                        ? null
                        : sku.getVarianteNombre() + ": " + sku.getVarianteValor(),
                sku.getProducto().getFoto400Url(),
                stock);
    }
}
