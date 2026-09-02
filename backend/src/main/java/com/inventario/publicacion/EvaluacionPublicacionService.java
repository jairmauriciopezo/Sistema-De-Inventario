package com.inventario.publicacion;

import com.inventario.envio.EnvioService;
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
 * <p>US-21: this service decides what has to be sent AND queues it, in the same
 * transaction as the movement that caused it. Actually reaching the platform is
 * the worker's job. Nothing here writes {@code ultima_cantidad_enviada}: that
 * column records what was really pushed, and claiming a push that never
 * happened would make the system stop sending the value it still owes.
 */
@Service
public class EvaluacionPublicacionService {

    private static final Logger log = LoggerFactory.getLogger(EvaluacionPublicacionService.class);

    private final PublicacionRepository publicacionRepository;
    private final MovimientoRepository movimientoRepository;
    private final EnvioService envioService;

    public EvaluacionPublicacionService(PublicacionRepository publicacionRepository,
                                        MovimientoRepository movimientoRepository,
                                        EnvioService envioService) {
        this.publicacionRepository = publicacionRepository;
        this.movimientoRepository = movimientoRepository;
        this.envioService = envioService;
    }

    /**
     * What each affected channel has to be told, for the SKUs whose stock just
     * moved, queued on the way out. Only the pairs whose calculated value
     * changed come back: an unchanged value sends nothing.
     *
     * <p>Runs in the caller's transaction on purpose. Either the movement and
     * the message it owes both exist, or neither does.
     */
    @Transactional
    public List<CambioDePublicacion> evaluar(Collection<UUID> skuIds) {
        return procesar(skuIds, false);
    }

    /**
     * US-22: "una acción para forzar el reenvío de un SKU".
     *
     * <p>Reencola el valor calculado HOY, no el que quedó guardado en un envío
     * viejo: si alguien fuerza un reenvío es porque quiere que la plataforma
     * quede con lo que el sistema sabe ahora.
     */
    @Transactional
    public List<CambioDePublicacion> reencolar(Collection<UUID> skuIds) {
        return procesar(skuIds, true);
    }

    private List<CambioDePublicacion> procesar(Collection<UUID> skuIds, boolean forzando) {
        if (skuIds == null || skuIds.isEmpty()) {
            return List.of();
        }

        Map<UUID, Long> stockPorSku = new HashMap<>();
        for (Object[] fila : movimientoRepository.sumarCantidadPorSku(skuIds)) {
            stockPorSku.put((UUID) fila[0], ((Number) fila[1]).longValue());
        }

        List<CambioDePublicacion> cambios = new java.util.ArrayList<>();
        for (Publicacion publicacion : publicacionRepository.deLosSkus(skuIds)) {
            if (!publicacion.isActivo() || !publicacion.getCanal().isActivo()) {
                continue;
            }
            CambioDePublicacion cambio = evaluarUna(publicacion,
                    stockPorSku.getOrDefault(publicacion.getSku().getId(), 0L));
            // Regla 5: un valor que no se movió no manda nada. Forzar es la
            // excepción explícita que pide US-22, y la pide una persona.
            if (!forzando && seMantiene(cambio)) {
                continue;
            }
            cambios.add(cambio);

            // US-21. A publicacion without an external code cannot be sent
            // anywhere -- the platform does not know this product -- so it is
            // reported by US-23 rather than queued as a message that could only
            // ever fail.
            if (publicacion.getSkuExterno() != null) {
                envioService.encolar(publicacion, cambio.cantidadCalculada(), forzando);
            }
        }

        if (!cambios.isEmpty()) {
            log.info("Publicación: {} cambio(s) encolados o pendientes de código externo: {}",
                    cambios.size(), cambios);
        }
        return cambios;
    }

    private CambioDePublicacion evaluarUna(Publicacion publicacion, long stock) {
        // Regla 4, en el único sitio donde vive: la pantalla de US-20 muestra
        // exactamente este número.
        Integer tope = CantidadPublicada.topeEfectivo(
                publicacion.getTope(), publicacion.getCanal().getTopePorDefecto());

        return new CambioDePublicacion(
                publicacion.getSku().getId(),
                publicacion.getSku().getSku(),
                publicacion.getCanal().getNombre(),
                publicacion.getSkuExterno(),
                publicacion.getUltimaCantidadEnviada(),
                CantidadPublicada.calcular(tope, stock, publicacion.getReserva()),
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
