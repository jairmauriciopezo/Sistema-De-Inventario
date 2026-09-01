package com.inventario.movimiento;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MovimientoRepository extends JpaRepository<Movimiento, UUID> {

    /** US-05: a producto with movements may only be deactivated, never deleted. */
    boolean existsBySkuIdIn(Collection<UUID> skuIds);

    /**
     * Rule 1: the stock of a SKU IS the algebraic sum of its movements. There is
     * no stored total to read instead, by design.
     */
    @Query("""
            SELECT m.sku.id, COALESCE(SUM(m.cantidad), 0)
            FROM Movimiento m WHERE m.sku.id IN :skuIds GROUP BY m.sku.id
            """)
    List<Object[]> sumarCantidadPorSku(Collection<UUID> skuIds);

    /**
     * US-10: the current average cost is the one carried by the latest movement,
     * for the same reason stock is not stored anywhere.
     *
     * <p>DISTINCT ON is PostgreSQL's way of saying "one row per group, the first
     * by this order". The project is committed to PostgreSQL 16.
     */
    @Query(value = """
            SELECT DISTINCT ON (sku_id) sku_id, costo_promedio_resultante
            FROM movimiento
            WHERE sku_id IN (:skuIds) AND costo_promedio_resultante IS NOT NULL
            ORDER BY sku_id, ocurrido_en DESC, creado_en DESC
            """, nativeQuery = true)
    List<Object[]> costoPromedioActualPorSku(Collection<UUID> skuIds);

    /**
     * US-15: "los reportes permiten filtrar los movimientos por motivo". El
     * motivo es el tipo, así que el filtro cae sobre una columna indexada.
     * Un tipo nulo trae todos.
     */
    @Query("""
            SELECT m FROM Movimiento m
            LEFT JOIN FETCH m.usuario
            JOIN FETCH m.sku s
            JOIN FETCH s.producto
            WHERE (:tipo IS NULL OR m.tipo = :tipo)
            ORDER BY m.ocurridoEn DESC, m.creadoEn DESC
            """)
    List<Movimiento> reporte(TipoMovimiento tipo, org.springframework.data.domain.Pageable pagina);

    /** US-04: the complete history of one SKU, oldest first, as a ledger reads. */
    @Query("""
            SELECT m FROM Movimiento m
            LEFT JOIN FETCH m.usuario
            WHERE m.sku.id = :skuId
            ORDER BY m.ocurridoEn ASC, m.creadoEn ASC
            """)
    List<Movimiento> historialDe(UUID skuId);

    /**
     * The ids of the movements that were annulled. US-07 keeps no "anulado"
     * flag -- setting one would be an UPDATE, which rule 1 forbids -- so being
     * annulled IS the existence of the inverse row pointing back at it.
     */
    @Query("""
            SELECT m.movimientoAnulado.id FROM Movimiento m
            WHERE m.movimientoAnulado.id IS NOT NULL AND m.sku.id = :skuId
            """)
    List<UUID> idsAnuladosDe(UUID skuId);

    /**
     * US-12: the entries a confirmed documento produced that no reversal points
     * at yet. Voiding the document inverts these and only these, so voiding
     * twice cannot double-count.
     */
    @Query("""
            SELECT m FROM Movimiento m
            JOIN FETCH m.sku
            WHERE m.lineaDoc.documento.id = :documentoId
              AND m.movimientoAnulado IS NULL
              AND NOT EXISTS (SELECT 1 FROM Movimiento a WHERE a.movimientoAnulado = m)
            """)
    List<Movimiento> entradasVivasDeDocumento(UUID documentoId);

    /** US-18: la salida con la que se prestó, para saber a qué costo volver. */
    @Query("""
            SELECT m FROM Movimiento m
            WHERE m.prestamo.id = :prestamoId
              AND m.tipo = com.inventario.movimiento.TipoMovimiento.SALIDA_PRESTAMO
            """)
    List<Movimiento> salidaDePrestamo(UUID prestamoId);

    /** True once some row points at this one as annulled (US-07). */
    boolean existsByMovimientoAnuladoId(UUID movimientoId);

    /**
     * US-09: the live initial inventory of a SKU -- the one no reversal points
     * at. Annulling it is what lets the shelf be counted again.
     */
    @Query("""
            SELECT m FROM Movimiento m
            WHERE m.sku.id = :skuId AND m.tipo = com.inventario.movimiento.TipoMovimiento.INVENTARIO_INICIAL
              AND m.movimientoAnulado IS NULL
              AND NOT EXISTS (SELECT 1 FROM Movimiento a WHERE a.movimientoAnulado = m)
            """)
    List<Movimiento> inventarioInicialVivoDe(UUID skuId);

    /** US-09: which of these SKUs already carry a live initial inventory. */
    @Query("""
            SELECT DISTINCT m.sku.id FROM Movimiento m
            WHERE m.sku.id IN :skuIds
              AND m.tipo = com.inventario.movimiento.TipoMovimiento.INVENTARIO_INICIAL
              AND m.movimientoAnulado IS NULL
              AND NOT EXISTS (SELECT 1 FROM Movimiento a WHERE a.movimientoAnulado = m)
            """)
    List<UUID> skusConInventarioInicialVivo(Collection<UUID> skuIds);

    /** US-09: how many SKUs already carry a live initial inventory. */
    @Query("""
            SELECT COUNT(DISTINCT m.sku.id) FROM Movimiento m
            WHERE m.tipo = com.inventario.movimiento.TipoMovimiento.INVENTARIO_INICIAL
              AND m.movimientoAnulado IS NULL
              AND NOT EXISTS (SELECT 1 FROM Movimiento a WHERE a.movimientoAnulado = m)
            """)
    long contarSkusConInventarioInicial();
}
