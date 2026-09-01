package com.inventario.publicacion;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PublicacionRepository extends JpaRepository<Publicacion, UUID> {

    // The sku is fetched too: the evaluation names it, and with open-in-view
    // off a lazy load per publicacion is one query per row for nothing.
    @Query("SELECT p FROM Publicacion p JOIN FETCH p.canal JOIN FETCH p.sku WHERE p.sku.id IN :skuIds")
    List<Publicacion> deLosSkus(Collection<UUID> skuIds);

    /** US-20/US-23: todas las publicaciones de un canal, para configurarlas. */
    @Query("""
            SELECT p FROM Publicacion p
            JOIN FETCH p.canal JOIN FETCH p.sku s JOIN FETCH s.producto
            WHERE p.canal.id = :canalId
            ORDER BY s.sku
            """)
    List<Publicacion> deCanal(UUID canalId);

    Optional<Publicacion> findBySkuIdAndCanalId(UUID skuId, UUID canalId);

    /** El índice único de V5 ya lo garantiza; esto es para dar un mensaje útil. */
    @Query("SELECT p FROM Publicacion p JOIN FETCH p.sku WHERE p.canal.id = :canalId AND p.skuExterno = :codigo")
    Optional<Publicacion> porCodigoExterno(UUID canalId, String codigo);

    long countByCanalId(UUID canalId);

    /** US-23: los que no se sincronizan porque todavía no tienen código. */
    long countByCanalIdAndSkuExternoIsNull(UUID canalId);

    /** US-23: el cruce por UPC. Un UPC puede caer en varias variantes (regla 10). */
    @Query("""
            SELECT p FROM Publicacion p JOIN FETCH p.sku
            WHERE p.canal.id = :canalId AND p.sku.id IN :skuIds
            """)
    List<Publicacion> deCanalYSkus(UUID canalId, Collection<UUID> skuIds);
}
