package com.inventario.compras;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
