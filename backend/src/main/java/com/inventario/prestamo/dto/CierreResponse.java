package com.inventario.prestamo.dto;

import com.inventario.prestamo.PrestamoCierre;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** US-19: distingue lo devuelto en producto, lo pagado en efectivo y la merma. */
public record CierreResponse(
        UUID id,
        String tipoCierre,
        int cantidad,
        String destino,
        String skuRecibido,
        BigDecimal costoRecibido,
        BigDecimal montoPagado,
        OffsetDateTime creadoEn) {

    public static CierreResponse de(PrestamoCierre cierre) {
        return new CierreResponse(
                cierre.getId(),
                cierre.getTipoCierre().name(),
                cierre.getCantidad(),
                cierre.getDestino() == null ? null : cierre.getDestino().name(),
                cierre.getSkuRecibido() == null ? null : cierre.getSkuRecibido().getSku(),
                cierre.getCostoRecibido(),
                cierre.getMontoPagado(),
                cierre.getCreadoEn());
    }
}
