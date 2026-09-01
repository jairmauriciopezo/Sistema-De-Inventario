package com.inventario.publicacion.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * US-20 y US-23: cómo se publica un SKU en un canal.
 *
 * <p>{@code cantidadPublicada} se calcula con la regla 4 y no se guarda en
 * ningún lado; {@code ultimaCantidadEnviada} sí, porque es lo que de verdad
 * recibió la plataforma y de esa comparación sale la regla 5.
 */
public record PublicacionResponse(
        UUID id,
        UUID skuId,
        String sku,
        String producto,
        String variante,
        UUID canalId,
        String canal,
        String canalCodigo,
        boolean canalActivo,
        /** El tope propio del SKU. Null = hereda el del canal. */
        Integer tope,
        /** El que rige: el propio, o el del canal. */
        Integer topeEfectivo,
        int reserva,
        BigDecimal precio,
        String skuExterno,
        long stock,
        /** Regla 4: min(tope, stock - reserva). */
        int cantidadPublicada,
        Integer ultimaCantidadEnviada,
        /** US-23: sin código externo este SKU no se sincroniza con este canal. */
        boolean sincronizable,
        /** US-25: lo que cobra la plataforma. */
        BigDecimal comisionPorcentaje,
        BigDecimal comision,
        BigDecimal costoPromedio,
        /** precio - comisión - costo. Null si falta el precio o el costo. */
        BigDecimal margen) {
}
