package com.inventario.prestamo.dto;

import com.inventario.prestamo.Prestamo;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * US-17 y US-19.
 *
 * <p>{@code pendiente} y {@code diasTranscurridos} se calculan, no se guardan:
 * no hay columna de estado porque el cierre parcial la haría mentir.
 */
public record PrestamoResponse(
        UUID id,
        UUID terceroId,
        String tercero,
        UUID skuId,
        String sku,
        String producto,
        String variante,
        int cantidad,
        /** cantidad - suma de los cierres. Cero es un préstamo cerrado. */
        int pendiente,
        long diasTranscurridos,
        /** US-19: lo pendiente valorizado al costo promedio vigente. */
        BigDecimal valorPendiente,
        OffsetDateTime creadoEn,
        List<CierreResponse> cierres) {

    public static PrestamoResponse de(Prestamo prestamo, int cerrado, BigDecimal costoPromedio,
                                      List<CierreResponse> cierres) {
        int pendiente = prestamo.getCantidad() - cerrado;
        var sku = prestamo.getSku();
        return new PrestamoResponse(
                prestamo.getId(),
                prestamo.getTercero().getId(),
                prestamo.getTercero().getNombre(),
                sku.getId(),
                sku.getSku(),
                sku.getProducto().getNombre(),
                sku.getVarianteValor(),
                prestamo.getCantidad(),
                pendiente,
                java.time.Duration.between(prestamo.getCreadoEn(), OffsetDateTime.now()).toDays(),
                costoPromedio == null
                        ? null
                        : costoPromedio.multiply(BigDecimal.valueOf(pendiente)),
                prestamo.getCreadoEn(),
                cierres);
    }
}
