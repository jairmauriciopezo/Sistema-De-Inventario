package com.inventario.publicacion.dto;

import java.util.UUID;

/**
 * Rule 5: one SKU-channel pair whose calculated published quantity no longer
 * matches what was last sent, and therefore has to be pushed.
 *
 * <p>The push itself is US-21 and is not implemented. What this delivery does
 * is decide, correctly, WHAT would have to be sent -- which is what "tras la
 * confirmación se dispara la evaluación de publicación" asks for.
 */
public record CambioDePublicacion(
        UUID skuId,
        String sku,
        String canal,
        String skuExterno,
        /** What was last pushed to the platform. Null = never pushed. */
        Integer cantidadEnviada,
        /** min(tope, stock - reserva), floored at zero. */
        int cantidadCalculada,
        long stock,
        int reserva,
        Integer tope) {

    /** Null external code means the channel cannot receive this SKU yet (US-23). */
    public boolean listoParaEnviar() {
        return skuExterno != null;
    }
}
