package com.inventario.catalogo;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductoRepository extends JpaRepository<Producto, UUID> {

    boolean existsByCodigoIgnoreCase(String codigo);

    @EntityGraph(attributePaths = "skus")
    Optional<Producto> findWithSkusById(UUID id);

    @EntityGraph(attributePaths = "skus")
    List<Producto> findAllByOrderByNombreAsc();
}
