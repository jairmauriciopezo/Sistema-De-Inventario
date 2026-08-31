-- US-09 asks for at most one initial inventory per SKU. US-07 says any movement
-- can be annulled. The two together mean "at most one LIVE one", and that is not
-- something a partial unique index can express on an append-only table: the
-- original keeps movimiento_anulado_id NULL forever -- it is the REVERSAL that
-- carries the pointer -- so it never leaves the index and the slot never reopens.
--
-- The guarantee moves to a lock instead of a constraint: the service takes
-- SELECT ... FOR UPDATE on the sku row before counting the live ones, which
-- serialises two concurrent registrations just as strictly. The index below
-- stays to make that count cheap.
--
-- V6 is not edited. Dropping an index is a new migration, not a changed one.
DROP INDEX ux_movimiento_inventario_inicial;

CREATE INDEX ix_movimiento_inventario_inicial
    ON movimiento (sku_id)
    WHERE tipo = 'INVENTARIO_INICIAL';
