package com.inventario.catalogo.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One line of a SKU's history.
 *
 * <p>{@code anulado} and {@code anulaA} are derived, not stored: US-07 records
 * an annulment as an inverse row pointing at the original, because marking the
 * original would be an UPDATE and rule 1 forbids those.
 */
public record MovimientoResponse(
        UUID id,
        String tipo,
        int cantidad,
        OffsetDateTime ocurridoEn,
        String canalOrigen,
        String motivo,
        String referencia,
        BigDecimal costoUnitario,
        BigDecimal costoPromedioResultante,
        String usuario,
        boolean anulado,
        UUID anulaA) {

    /**
     * For a movement just written. It cannot be annulled yet -- nothing points
     * at it -- so the derived flag is false by construction.
     */
    public static MovimientoResponse recienCreado(com.inventario.movimiento.Movimiento movimiento) {
        return new MovimientoResponse(
                movimiento.getId(),
                movimiento.getTipo().name(),
                movimiento.getCantidad(),
                movimiento.getOcurridoEn(),
                movimiento.getCanalOrigen().name(),
                movimiento.getMotivo(),
                movimiento.getReferencia(),
                movimiento.getCostoUnitario(),
                movimiento.getCostoPromedioResultante(),
                movimiento.getUsuario().getNombre(),
                false,
                movimiento.getMovimientoAnulado() == null ? null : movimiento.getMovimientoAnulado().getId());
    }
}
