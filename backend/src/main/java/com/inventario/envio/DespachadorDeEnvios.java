package com.inventario.envio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * US-21: the worker that pays the queue.
 *
 * <p>It lives apart from {@link EnvioService} on purpose: the loop must call a
 * transactional method on another bean, or each attempt would share one
 * transaction and a single platform failure would roll back the messages that
 * had already gone through.
 *
 * <p>Off in tests. A worker firing in the background while a test truncates
 * tables produces failures nobody can reproduce.
 */
@Component
@ConditionalOnProperty(name = "inventario.envio.trabajador", havingValue = "true", matchIfMissing = true)
public class DespachadorDeEnvios {

    private static final Logger log = LoggerFactory.getLogger(DespachadorDeEnvios.class);

    /**
     * How many messages one pass takes. With ~200 SKUs and three channels the
     * whole queue fits in a pass; the cap only stops one burst from holding the
     * worker for minutes.
     */
    private static final int LOTE = 100;

    private final EnvioService envioService;

    public DespachadorDeEnvios(EnvioService envioService) {
        this.envioService = envioService;
    }

    @Scheduled(fixedDelayString = "${inventario.envio.intervalo-ms:60000}",
            initialDelayString = "${inventario.envio.retraso-inicial-ms:15000}")
    public void despachar() {
        List<UUID> pendientes = envioService.porDespachar(LOTE);
        if (pendientes.isEmpty()) {
            return;
        }

        int enviados = 0;
        for (UUID id : pendientes) {
            if (envioService.despacharUno(id)) {
                enviados++;
            }
        }
        log.info("Envíos: {} de {} aceptados por las plataformas.", enviados, pendientes.size());
    }
}
