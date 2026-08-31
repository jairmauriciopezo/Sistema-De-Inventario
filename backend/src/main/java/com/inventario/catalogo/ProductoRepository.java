package com.inventario.catalogo;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductoRepository extends JpaRepository<Producto, UUID> {

    boolean existsByCodigoIgnoreCase(String codigo);

    @EntityGraph(attributePaths = "skus")
    Optional<Producto> findByCodigoIgnoreCase(String codigo);

    @EntityGraph(attributePaths = "skus")
    Optional<Producto> findWithSkusById(UUID id);

    @EntityGraph(attributePaths = "skus")
    List<Producto> findAllByOrderByNombreAsc();

    @EntityGraph(attributePaths = "skus")
    List<Producto> findByIdInOrderByNombreAsc(Collection<UUID> ids);

    /**
     * US-04: type-ahead over nombre, marca, codigo, SKU and UPC. Returns ids
     * only, because a DISTINCT over a fetch join is not something Hibernate
     * orders reliably; the caller loads them with their SKUs in one second go.
     *
     * <p>A plain LIKE is the right tool at ~200 SKUs. A trigram index would only
     * earn its keep at a scale this catalogue is not going to reach.
     */
    @Query("""
            SELECT DISTINCT p.id FROM Producto p LEFT JOIN p.skus s
            WHERE lower(p.nombre) LIKE lower(concat('%', :texto, '%'))
               OR lower(p.codigo) LIKE lower(concat('%', :texto, '%'))
               OR lower(p.marca)  LIKE lower(concat('%', :texto, '%'))
               OR lower(s.sku)    LIKE lower(concat('%', :texto, '%'))
               OR s.upc           LIKE concat('%', :texto, '%')
            """)
    List<UUID> buscarIds(String texto);
}
