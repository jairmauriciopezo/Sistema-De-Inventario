package com.inventario.publicacion;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PublicacionRepository extends JpaRepository<Publicacion, UUID> {

    @Query("SELECT p FROM Publicacion p JOIN FETCH p.canal WHERE p.sku.id IN :skuIds")
    List<Publicacion> deLosSkus(Collection<UUID> skuIds);
}
