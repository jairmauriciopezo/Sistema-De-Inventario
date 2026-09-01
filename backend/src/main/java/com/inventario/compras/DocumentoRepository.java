package com.inventario.compras;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentoRepository extends JpaRepository<Documento, UUID> {

    boolean existsByProveedorId(UUID proveedorId);

    boolean existsByProveedorIdAndTipoDocumentoAndNumeroIgnoreCase(
            UUID proveedorId, TipoDocumento tipoDocumento, String numero);

    @EntityGraph(attributePaths = {"lineas", "proveedor"})
    Optional<Documento> findWithLineasById(UUID id);

    /** US-14: the document history of one supplier. */
    @EntityGraph(attributePaths = "proveedor")
    List<Documento> findByProveedorIdOrderByFechaEmisionDesc(UUID proveedorId);

    @EntityGraph(attributePaths = "proveedor")
    List<Documento> findAllByOrderByFechaEmisionDescCreadoEnDesc();

    /**
     * The total of each documento, aggregated in the database. The listing does
     * not load the lines, and walking them per row to add up a column would be
     * one query per document.
     */
    @Query("""
            SELECT l.documento.id, SUM(l.cantidad * l.costoUnitario)
            FROM LineaDoc l WHERE l.documento.id IN :documentoIds
            GROUP BY l.documento.id
            """)
    List<Object[]> totalesDe(java.util.Collection<UUID> documentoIds);
}
