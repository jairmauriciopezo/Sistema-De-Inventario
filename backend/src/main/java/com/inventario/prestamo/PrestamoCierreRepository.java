package com.inventario.prestamo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PrestamoCierreRepository extends JpaRepository<PrestamoCierre, UUID> {

    /**
     * US-17/US-18: lo cerrado de cada préstamo. No hay columna de estado porque
     * el cierre parcial la haría mentir: lo pendiente es
     * {@code cantidad - SUM(cierres.cantidad)}.
     */
    @Query("""
            SELECT c.prestamo.id, COALESCE(SUM(c.cantidad), 0)
            FROM PrestamoCierre c WHERE c.prestamo.id IN :prestamoIds
            GROUP BY c.prestamo.id
            """)
    List<Object[]> cerradoPorPrestamo(Collection<UUID> prestamoIds);

    @Query("""
            SELECT c FROM PrestamoCierre c
            LEFT JOIN FETCH c.skuRecibido s LEFT JOIN FETCH s.producto
            WHERE c.prestamo.id IN :prestamoIds
            ORDER BY c.creadoEn ASC
            """)
    List<PrestamoCierre> deLosPrestamos(Collection<UUID> prestamoIds);
}
