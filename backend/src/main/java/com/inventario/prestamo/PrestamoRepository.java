package com.inventario.prestamo;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PrestamoRepository extends JpaRepository<Prestamo, UUID> {

    /**
     * US-18: el tope "los cierres no pueden pasar de lo prestado" cruza filas y
     * ninguna restricción de la base lo puede expresar. Este candado sobre el
     * préstamo es lo único que serializa dos cierres simultáneos.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Prestamo p WHERE p.id = :id")
    Optional<Prestamo> bloquearParaCierre(UUID id);

    @Query("""
            SELECT p FROM Prestamo p
            JOIN FETCH p.tercero JOIN FETCH p.sku s JOIN FETCH s.producto
            ORDER BY p.creadoEn ASC
            """)
    List<Prestamo> todosConDetalle();

    @Query("""
            SELECT p FROM Prestamo p
            JOIN FETCH p.tercero JOIN FETCH p.sku s JOIN FETCH s.producto
            WHERE p.tercero.id = :terceroId
            ORDER BY p.creadoEn DESC
            """)
    List<Prestamo> deTercero(UUID terceroId);

    boolean existsByTerceroId(UUID terceroId);
}
