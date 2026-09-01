package com.inventario.compras;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** US-13: the memory of which SKU each supplier code means. */
public interface MapeoCodigoProveedorRepository extends JpaRepository<MapeoCodigoProveedor, UUID> {

    /**
     * Resolution is case-insensitive: a supplier writes AV-100 on one guía and
     * av-100 on the next, and both mean the same frame.
     */
    @Query("""
            SELECT m FROM MapeoCodigoProveedor m
            WHERE m.proveedor.id = :proveedorId AND upper(m.codigoProveedor) = upper(:codigo)
            """)
    Optional<MapeoCodigoProveedor> resolver(UUID proveedorId, String codigo);

    /** US-13: the screen that lists and edits the saved equivalences. */
    @Query("""
            SELECT m FROM MapeoCodigoProveedor m
            JOIN FETCH m.sku s JOIN FETCH s.producto
            WHERE m.proveedor.id = :proveedorId
            ORDER BY upper(m.codigoProveedor)
            """)
    List<MapeoCodigoProveedor> deProveedor(UUID proveedorId);

    long countByProveedorId(UUID proveedorId);
}
