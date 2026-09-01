package com.inventario.publicacion;

import com.inventario.movimiento.MovimientoRepository;
import com.inventario.publicacion.dto.CambioDePublicacion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Rules 4 and 5, and the last acceptance criterion of US-12.
 *
 * <p>Rule 4: the published quantity is CALCULATED, never stored --
 * {@code min(tope, stock_real - reserva)}, where the tope is a ceiling and
 * never a floor.
 *
 * <p>Rule 5: what triggers a push is the calculated value CHANGING, not the
 * sale. If the value did not move, nothing is sent; if it did, it goes to every
 * affected channel and not only to the one that caused the movement.
 *
 * <p>Scope: this service decides what would have to be sent. Actually sending
 * it is US-21, with its retry queue (US-22) and its push log, none of which
 * exist yet. Nothing here writes {@code ultima_cantidad_enviada}: that column
 * records what was really pushed, and claiming a push that never happened would
 * make the system stop sending the value it still owes the channel.
 */
@Service
public class EvaluacionPublicacionService {

    private static final Logger log = LoggerFactory.getLogger(EvaluacionPublicacionService.class);

    private final PublicacionRepository publicacionRepository;
    private final MovimientoRepository movimientoRepository;

    public EvaluacionPublicacionService(PublicacionRepository publicacionRepository,
                                        MovimientoRepository movimientoRepository) {
        this.publicacionRepository = publicacionRepository;
        this.movimientoRepository = movimientoRepository;
    }

    /**
     * What each affected channel would have to be told, for the SKUs whose
     * stock just moved. Only the pairs whose calculated value changed come
     * back: an unchanged value sends nothing.
     */
    @Transactional(readOnly = true)
    public List<CambioDePublicacion> evaluar(Collection<UUID> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return List.of();
        }

        Map<UUID, Long> stockPorSku = new HashMap<>();
        for (Object[] fila : movimientoRepository.sumarCantidadPorSku(skuIds)) {
            stockPorSku.put((UUID) fila[0], ((Number) fila[1]).longValue());
        }

        List<CambioDePublicacion> cambios = publicacionRepository.deLosSkus(skuIds).stream()
                .filter(Publicacion::isActivo)
                .filter(publicacion -> publicacion.getCanal().isActivo())
                .map(publicacion -> evaluarUna(publicacion, stockPorSku.getOrDefault(
                        publicacion.getSku().getId(), 0L)))
                .filter(cambio -> !seMantiene(cambio))
                .toList();

        if (!cambios.isEmpty()) {
            // Until US-21 has somewhere to write this, the log is the record.
            log.info("Publicación por evaluar: {} cambio(s) pendientes de envío: {}",
                    cambios.size(), cambios);
        }
        return cambios;
    }

    private CambioDePublicacion evaluarUna(Publicacion publicacion, long stock) {
        Integer tope = publicacion.getTope() != null
                ? publicacion.getTope()
                : publicacion.getCanal().getTopePorDefecto();

        long disponible = stock - publicacion.getReserva();
        // The tope is a ceiling: with no tope the whole available stock is
        // offered, never more. Negative available stock publishes zero rather
        // than a negative quantity no platform would accept.
        long calculada = tope == null ? disponible : Math.min(tope, disponible);

        return new CambioDePublicacion(
                publicacion.getSku().getId(),
                publicacion.getSku().getSku(),
                publicacion.getCanal().getNombre(),
                publicacion.getSkuExterno(),
                publicacion.getUltimaCantidadEnviada(),
                (int) Math.max(0, calculada),
                stock,
                publicacion.getReserva(),
                tope);
    }

    /** Rule 5: nothing to send when the calculated value did not move. */
    private boolean seMantiene(CambioDePublicacion cambio) {
        return cambio.cantidadEnviada() != null
                && cambio.cantidadEnviada() == cambio.cantidadCalculada();
    }
}
