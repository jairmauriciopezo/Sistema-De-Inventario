package com.inventario.movimiento;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.UUID;

public interface MovimientoRepository extends JpaRepository<Movimiento, UUID> {

    /** US-05: a producto with movements may only be deactivated, never deleted. */
    boolean existsBySkuIdIn(Collection<UUID> skuIds);
}
