package com.inventario.envio;

import com.inventario.envio.dto.EnvioResponse;
import com.inventario.envio.dto.ResumenDeEnvios;
import com.inventario.publicacion.Canal;
import com.inventario.publicacion.Publicacion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * US-21: what the system owes each platform, and the one place that pays it.
 *
 * <p>The queue exists so that registering a sale never waits on three
 * platforms: the movement writes what has to be said, in the same transaction,
 * and the worker says it afterwards. If the process dies in between, the rows
 * are still there.
 *
 * <p>Nothing here decides how much to publish. Rule 4 lives in
 * {@link com.inventario.publicacion.CantidadPublicada} and rule 5 in the
 * evaluation; this service only carries the resulting number.
 */
@Service
public class EnvioService {

    private static final Logger log = LoggerFactory.getLogger(EnvioService.class);

    private final EnvioRepository envioRepository;
    private final Map<String, ClienteDeCanal> clientes;

    public EnvioService(EnvioRepository envioRepository, List<ClienteDeCanal> clientes) {
        this.envioRepository = envioRepository;
        this.clientes = new HashMap<>();
        for (ClienteDeCanal cliente : clientes) {
            ClienteDeCanal anterior = this.clientes.put(cliente.codigo(), cliente);
            if (anterior != null) {
                // Silenciarlo dejaría el canal hablando con quien la lista haya
                // ordenado primero, que puede cambiar entre arranques.
                throw new IllegalStateException("Hay dos clientes para el canal "
                        + cliente.codigo() + ": " + anterior.getClass().getSimpleName()
                        + " y " + cliente.getClass().getSimpleName() + ".");
            }
        }
    }

    /**
     * Records that this publicacion owes the platform a new number.
     *
     * <p>Rule 5: a SKU that moves three times in a minute owes ONE message with
     * the final value. Updating the pending row is not editing history -- the
     * ledger is {@code movimiento} and is untouched by this; {@code envio} is
     * a to-do list.
     */
    @Transactional
    public void encolar(Publicacion publicacion, int cantidad) {
        encolar(publicacion, cantidad, false);
    }

    /**
     * @param forzando US-22: a person asked for this one, so it goes out now
     *                 with a full retry budget even if the value did not move
     */
    @Transactional
    public void encolar(Publicacion publicacion, int cantidad, boolean forzando) {
        Envio pendiente = envioRepository
                .findByPublicacionIdAndEstado(publicacion.getId(), EstadoEnvio.PENDIENTE)
                .orElse(null);

        Envio envio = pendiente != null ? pendiente : reutilizarFallido(publicacion);
        boolean estrenando = envio.getId() == null || envio.getEstado() != EstadoEnvio.PENDIENTE;

        envio.setPublicacion(publicacion);
        // What the channel was last told. It only changes when a send succeeds,
        // so re-queueing keeps pointing at the same starting value.
        envio.setCantidadAnterior(publicacion.getUltimaCantidadEnviada());
        envio.setCantidad(cantidad);
        envio.setEstado(EstadoEnvio.PENDIENTE);

        // Un mensaje que ya estaba esperando conserva su espera: la plataforma
        // sigue caída y un SKU que se mueve mucho no puede reiniciar el reloj
        // en cada venta. Uno que se había rendido, o que alguien fuerza,
        // arranca de nuevo: es una obligación nueva.
        if (forzando || estrenando) {
            envio.setIntentos(0);
            envio.setProximoIntentoEn(OffsetDateTime.now());
        }
        envioRepository.save(envio);
    }

    /**
     * US-22: a channel owes one number, so it has one message. Reusing the row
     * it gave up on keeps the panel from reporting a failure that a later
     * movement already superseded.
     */
    private Envio reutilizarFallido(Publicacion publicacion) {
        return envioRepository
                .fallidosDe(publicacion.getId(), PageRequest.of(0, 1)).stream()
                .findFirst()
                .orElseGet(Envio::new);
    }

    /** US-21: the ids the worker should take next, zeroes first. */
    @Transactional(readOnly = true)
    public List<UUID> porDespachar(int limite) {
        return envioRepository.idsPorDespachar(OffsetDateTime.now(), PageRequest.of(0, limite));
    }

    /**
     * One attempt, in its own transaction so that one platform being down does
     * not roll back the message that already reached another.
     *
     * @return true if the platform took it
     */
    @Transactional
    public boolean despacharUno(UUID envioId) {
        Envio envio = envioRepository.bloquearPendiente(envioId).orElse(null);
        if (envio == null) {
            // Another worker took it, or it is no longer pending.
            return false;
        }

        Publicacion publicacion = envio.getPublicacion();
        Canal canal = publicacion.getCanal();
        envio.setEnviadoEn(OffsetDateTime.now());

        try {
            publicar(canal, publicacion, envio.getCantidad());
        } catch (RuntimeException fallo) {
            // US-21: the result is part of the record. The message is the one a
            // person will read in the panel, so it names the channel.
            envio.setIntentos(envio.getIntentos() + 1);
            envio.setUltimoError(motivo(fallo));

            // US-22: espera creciente, y al agotarse deja de intentar para que
            // alguien lo mire. Una cola que nunca se rinde es una cola que
            // nadie revisa.
            Duration espera = EsperaDeReintento.despuesDe(envio.getIntentos());
            if (espera == null) {
                envio.setEstado(EstadoEnvio.FALLIDO);
            } else {
                envio.setProximoIntentoEn(OffsetDateTime.now().plus(espera));
            }

            log.warn("Envío a {} para {} falló en el intento {} de {}: {}",
                    canal.getNombre(), publicacion.getSku().getSku(),
                    envio.getIntentos(), EsperaDeReintento.INTENTOS, motivo(fallo));
            return false;
        }

        envio.setEstado(EstadoEnvio.ENVIADO);
        envio.setUltimoError(null);
        envio.setIntentos(envio.getIntentos() + 1);
        // Only a real acknowledgement writes this. Claiming a push that never
        // happened would make the system stop sending the value it still owes.
        publicacion.setUltimaCantidadEnviada(envio.getCantidad());
        return true;
    }

    /** US-22: el panel. Los conteos son de toda la cola, las listas van recortadas. */
    @Transactional(readOnly = true)
    public ResumenDeEnvios resumen(int limite) {
        return new ResumenDeEnvios(
                envioRepository.countByEstado(EstadoEnvio.PENDIENTE),
                envioRepository.countByEstado(EstadoEnvio.FALLIDO),
                lista(EstadoEnvio.FALLIDO, limite),
                lista(EstadoEnvio.PENDIENTE, limite));
    }

    private List<EnvioResponse> lista(EstadoEnvio estado, int limite) {
        return envioRepository.conDetalle(estado, PageRequest.of(0, limite)).stream()
                .map(EnvioResponse::de)
                .toList();
    }

    /**
     * US-22: "forzar el reenvío de toda la cola pendiente".
     *
     * <p>Suelta la espera de lo que se rindió y de lo que está esperando su
     * turno. No envía acá mismo: el trabajador lo toma en la pasada siguiente,
     * que es el mismo camino por el que sale todo lo demás.
     */
    @Transactional
    public int forzarLaCola() {
        OffsetDateTime ahora = OffsetDateTime.now();
        List<UUID> ids = envioRepository.idsEnEspera(ahora);
        return ids.isEmpty() ? 0 : envioRepository.soltarEspera(ids, ahora);
    }

    private void publicar(Canal canal, Publicacion publicacion, int cantidad) {
        ClienteDeCanal cliente = clientes.get(canal.getCodigo());
        if (cliente == null || !cliente.estaConfigurado()) {
            throw new EnvioFallido("El canal " + canal.getNombre()
                    + " está activo pero no tiene credenciales configuradas.");
        }
        if (publicacion.getSkuExterno() == null) {
            throw new EnvioFallido("El SKU " + publicacion.getSku().getSku()
                    + " no tiene código externo en " + canal.getNombre() + ".");
        }
        cliente.publicarStock(publicacion.getSkuExterno(), cantidad);
    }

    /** A NullPointerException with no message helps nobody reading the panel. */
    private String motivo(RuntimeException fallo) {
        String mensaje = fallo.getMessage();
        return mensaje == null || mensaje.isBlank()
                ? fallo.getClass().getSimpleName()
                : mensaje;
    }
}
