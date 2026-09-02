package com.inventario.envio;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EnvioRepository extends JpaRepository<Envio, UUID> {

    /** Rule 5: at most one message per publicacion is owed at a time. */
    Optional<Envio> findByPublicacionIdAndEstado(UUID publicacionId, EstadoEnvio estado);

    /**
     * US-21: the order the worker takes them in.
     *
     * <p>"Si el stock real llega a cero, todos los canales se actualizan a cero
     * de forma prioritaria": a zero jumps the queue, because publishing one
     * unit that is not there sells something the business cannot deliver.
     * Within the same priority it is oldest first.
     */
    @Query("""
            SELECT e.id FROM Envio e
            WHERE e.estado = com.inventario.envio.EstadoEnvio.PENDIENTE
            ORDER BY CASE WHEN e.cantidad = 0 THEN 0 ELSE 1 END, e.creadoEn
            """)
    List<UUID> idsPorDespachar(Pageable pagina);

    /**
     * Takes the row for this attempt. SKIP LOCKED (the -2 timeout) means a
     * second worker walks past a message already in flight instead of waiting
     * to send it a second time.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("SELECT e FROM Envio e WHERE e.id = :id AND e.estado = com.inventario.envio.EstadoEnvio.PENDIENTE")
    Optional<Envio> bloquearPendiente(UUID id);
}
