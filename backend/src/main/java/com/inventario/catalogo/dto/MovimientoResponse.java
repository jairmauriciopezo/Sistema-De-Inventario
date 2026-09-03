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
 *
 * <p>US-36: {@code saldoResultante} is the stock this SKU was left at by this
 * movement. Like the stock itself (rule 1) it is computed, never stored, and it
 * is computed over the WHOLE history: a filtered view still shows the real
 * balance at each moment, not the running total of whatever survived the
 * filter. It is null on the response to a write, where the history is not what
 * is being answered.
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
        Integer saldoResultante,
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
                null,
                false,
                movimiento.getMovimientoAnulado() == null ? null : movimiento.getMovimientoAnulado().getId());
    }
}
