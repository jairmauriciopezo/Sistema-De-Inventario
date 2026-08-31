package com.inventario.catalogo;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SkuRepository extends JpaRepository<Sku, UUID> {

    boolean existsBySkuIgnoreCase(String sku);

    List<Sku> findByProductoId(UUID productoId);

    /**
     * US-09: at most one live initial inventory per SKU. The rule spans rows of
     * an append-only table, so no constraint can hold it; locking the sku row
     * serialises two concurrent registrations instead, which is just as strict.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Sku s WHERE s.id = :id")
    Optional<Sku> bloquearParaConteo(UUID id);
}
