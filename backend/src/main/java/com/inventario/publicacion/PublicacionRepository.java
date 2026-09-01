package com.inventario.publicacion;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PublicacionRepository extends JpaRepository<Publicacion, UUID> {

    // The sku is fetched too: the evaluation names it, and with open-in-view
    // off a lazy load per publicacion is one query per row for nothing.
    @Query("SELECT p FROM Publicacion p JOIN FETCH p.canal JOIN FETCH p.sku WHERE p.sku.id IN :skuIds")
    List<Publicacion> deLosSkus(Collection<UUID> skuIds);
}
