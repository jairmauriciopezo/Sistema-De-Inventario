package com.inventario.compras.dto;

import com.inventario.compras.LineaDoc;

import java.math.BigDecimal;
import java.util.UUID;

public record LineaResponse(
        UUID id,
        Integer numeroLinea,
        UUID skuId,
        String sku,
        String producto,
        String codigoProveedor,
        String descripcionOriginal,
        Integer cantidad,
        BigDecimal costoUnitario,
        BigDecimal subtotal) {

    public static LineaResponse de(LineaDoc linea) {
        return new LineaResponse(
                linea.getId(),
                linea.getNumeroLinea(),
                linea.getSku() == null ? null : linea.getSku().getId(),
                linea.getSku() == null ? null : linea.getSku().getSku(),
                linea.getSku() == null ? null : linea.getSku().getProducto().getNombre(),
                linea.getCodigoProveedor(),
                linea.getDescripcionOriginal(),
                linea.getCantidad(),
                linea.getCostoUnitario(),
                linea.getCostoUnitario().multiply(BigDecimal.valueOf(linea.getCantidad())));
    }
}
