package com.inventario.catalogo;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SkuRepository extends JpaRepository<Sku, UUID> {

    boolean existsBySkuIgnoreCase(String sku);

    List<Sku> findByProductoId(UUID productoId);
}
