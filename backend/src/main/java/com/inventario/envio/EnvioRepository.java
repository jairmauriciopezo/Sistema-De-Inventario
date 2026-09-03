package com.inventario.envio;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EnvioRepository extends JpaRepository<Envio, UUID> {

    /** Rule 5: at most one message per publicacion is owed at a time. */
    Optional<Envio> findByPublicacionIdAndEstado(UUID publicacionId, EstadoEnvio estado);

    /**
     * US-22: the message this publicacion gave up on.
     *
     * <p>A new obligation reuses that row instead of leaving a failure behind
     * that the panel would keep reporting after the channel is already up to
     * date. A channel owes one number, so it has one message.
     */
    @Query("""
            SELECT e FROM Envio e
            WHERE e.publicacion.id = :publicacionId
              AND e.estado = com.inventario.envio.EstadoEnvio.FALLIDO
            ORDER BY e.actualizadoEn DESC
            """)
    List<Envio> fallidosDe(UUID publicacionId, Pageable pagina);

    /**
     * US-21: the order the worker takes them in.
     *
     * <p>"Si el stock real llega a cero, todos los canales se actualizan a cero
     * de forma prioritaria": a zero jumps the queue, because publishing one
     * unit that is not there sells something the business cannot deliver.
     * Within the same priority it is oldest first.
     *
     * <p>US-22: only what is due. A message waiting out its backoff is not.
     */
    @Query("""
            SELECT e.id FROM Envio e
            WHERE e.estado = com.inventario.envio.EstadoEnvio.PENDIENTE
              AND e.proximoIntentoEn <= :ahora
            ORDER BY CASE WHEN e.cantidad = 0 THEN 0 ELSE 1 END, e.creadoEn
            """)
    List<UUID> idsPorDespachar(OffsetDateTime ahora, Pageable pagina);

    /**
     * Takes the row for this attempt. SKIP LOCKED (the -2 timeout) means a
     * second worker walks past a message already in flight instead of sending
     * it a second time.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("SELECT e FROM Envio e WHERE e.id = :id AND e.estado = com.inventario.envio.EstadoEnvio.PENDIENTE")
    Optional<Envio> bloquearPendiente(UUID id);

    /** US-22: "el panel muestra la cantidad de envíos pendientes y fallidos". */
    long countByEstado(EstadoEnvio estado);

    /**
     * US-22: what the panel lists. Fetches everything it names, because with
     * open-in-view off a lazy hop per row is one query per line for nothing.
     */
    @Query("""
            SELECT e FROM Envio e
            JOIN FETCH e.publicacion p JOIN FETCH p.canal JOIN FETCH p.sku s JOIN FETCH s.producto
            WHERE e.estado = :estado
            ORDER BY e.actualizadoEn DESC
            """)
    List<Envio> conDetalle(EstadoEnvio estado, Pageable pagina);

    /** US-22: lo que está esperando, sea por haberse rendido o por su espera. */
    @Query("""
            SELECT e.id FROM Envio e
            WHERE e.estado = com.inventario.envio.EstadoEnvio.FALLIDO
               OR (e.estado = com.inventario.envio.EstadoEnvio.PENDIENTE AND e.proximoIntentoEn > :ahora)
            """)
    List<UUID> idsEnEspera(OffsetDateTime ahora);

    /**
     * US-22: "una acción para forzar el reenvío". Suelta la espera y devuelve
     * el presupuesto de intentos, para que el trabajador lo tome en la pasada
     * siguiente.
     */
    @Modifying
    @Query("""
            UPDATE Envio e
            SET e.estado = com.inventario.envio.EstadoEnvio.PENDIENTE,
                e.intentos = 0,
                e.proximoIntentoEn = :ahora
            WHERE e.id IN :ids
            """)
    int soltarEspera(List<UUID> ids, OffsetDateTime ahora);
}
