package com.inventario.catalogo.dto;

import com.inventario.movimiento.Movimiento;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * US-15: una fila del reporte de movimientos, que cruza SKUs. Lleva el producto
 * y el SKU porque quien filtra por motivo está mirando el negocio entero, no la
 * ficha de un producto.
 */
public record MovimientoDeReporteResponse(
        UUID id,
        UUID skuId,
        String sku,
        String producto,
        String variante,
        String tipo,
        int cantidad,
        OffsetDateTime ocurridoEn,
        String canalOrigen,
        String motivo,
        String referencia,
        BigDecimal costoUnitario,
        String usuario) {

    public static MovimientoDeReporteResponse de(Movimiento movimiento) {
        var sku = movimiento.getSku();
        return new MovimientoDeReporteResponse(
                movimiento.getId(),
                sku.getId(),
                sku.getSku(),
                sku.getProducto().getNombre(),
                sku.getVarianteValor(),
                movimiento.getTipo().name(),
                movimiento.getCantidad(),
                movimiento.getOcurridoEn(),
                movimiento.getCanalOrigen().name(),
                movimiento.getMotivo(),
                movimiento.getReferencia(),
                movimiento.getCostoUnitario(),
                movimiento.getUsuario().getNombre());
    }
}
