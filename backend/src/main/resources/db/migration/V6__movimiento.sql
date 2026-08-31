-- E2: the ledger. This is the core of the system and the last table created,
-- because it points outward (linea_doc, prestamo, prestamo_cierre) and nothing
-- points back at it: the ledger references the business documents, not the
-- other way round. That direction is what keeps the migrations free of
-- circular foreign keys.
--
-- Rule 1: there is no editable stock column anywhere in this schema. The stock
-- of a SKU IS SUM(movimiento.cantidad) over its rows.

CREATE TABLE movimiento (
    id                          UUID           PRIMARY KEY,
    sku_id                      UUID           NOT NULL REFERENCES sku (id),
    tipo                        VARCHAR(40)    NOT NULL,
    -- Signed. With a sign, SUM(cantidad) is literally the definition of stock
    -- from rule 1. With a positive quantity plus a separate sign column the
    -- definition becomes SUM(cantidad * signo) and depends on nobody ever
    -- forgetting the factor.
    cantidad                    INTEGER        NOT NULL,
    costo_unitario              NUMERIC(12, 2),
    -- US-10: weighted average cost AFTER applying this movement. Stored per
    -- row rather than on sku, for the same reason stock is not stored: the
    -- current cost is the value on the latest movement, and "the history shows
    -- the evolution of the cost over time" comes for free.
    costo_promedio_resultante   NUMERIC(12, 2),
    motivo                      TEXT,
    canal_origen                VARCHAR(20)    NOT NULL DEFAULT 'INTERNO',
    referencia                  VARCHAR(200),
    -- Rule 3. Format: {canal}:{orden_externa}:{linea_externa}:{accion}
    clave_idempotencia          VARCHAR(200),
    -- US-07: an annulment is the inverse row pointing at the original. There is
    -- deliberately no "anulado" boolean: marking the original would be an
    -- UPDATE, which rule 1 forbids and the trigger below rejects. A movement is
    -- annulled iff a row exists whose movimiento_anulado_id equals its id.
    movimiento_anulado_id       UUID           REFERENCES movimiento (id),
    linea_doc_id                UUID           REFERENCES linea_doc (id),
    prestamo_id                 UUID           REFERENCES prestamo (id),
    prestamo_cierre_id          UUID           REFERENCES prestamo_cierre (id),
    usuario_id                  UUID           NOT NULL REFERENCES usuario (id),
    -- When it happened. US-09 requires each SKU to record its initial
    -- inventory with its own date, which may not be today.
    ocurrido_en                 TIMESTAMPTZ    NOT NULL,
    -- When it was written. Never equal by definition, never editable.
    creado_en                   TIMESTAMPTZ    NOT NULL DEFAULT now(),

    -- E1-E4 movement types only. E5/E6 will add SALIDA_VENTA_CANAL and
    -- ENTRADA_DEVOLUCION_CANAL in a later migration; migrations are never
    -- edited once applied.
    -- The four motives of US-15 are these types and not a separate column, so
    -- "filter movements by motive" is an indexed filter on tipo and there are
    -- no two fields that can contradict each other.
    CONSTRAINT ck_movimiento_tipo CHECK (tipo IN (
        'INVENTARIO_INICIAL',
        'AJUSTE_CONTEO',
        'ENTRADA_COMPRA',
        'ENTRADA_DEVOLUCION_PRESTAMO',
        'SALIDA_VENTA_PRESENCIAL',
        'SALIDA_PRESTAMO',
        'SALIDA_MERMA',
        'SALIDA_USO_INTERNO'
    )),

    -- A historical fact of the entry, kept as a plain value and not as a
    -- foreign key to canal: editing a configuration row must never be able to
    -- rewrite the past. INTERNO and PRESENCIAL are not sales channels anyway.
    CONSTRAINT ck_movimiento_canal_origen CHECK (canal_origen IN (
        'INTERNO', 'PRESENCIAL', 'WEB', 'FALABELLA', 'RIPLEY'
    )),

    -- Sign is tied to type. An annulment row keeps the type of the original
    -- with the sign inverted, so that an annulled merma nets out against its
    -- merma in reports grouped by tipo; that is why the reversal branch is
    -- exempt.
    -- INVENTARIO_INICIAL admits zero: a counted empty shelf is valid data and
    -- must be distinguishable from a SKU not yet counted (US-09).
    CONSTRAINT ck_movimiento_cantidad_signo CHECK (
        movimiento_anulado_id IS NOT NULL
        OR (tipo = 'INVENTARIO_INICIAL' AND cantidad >= 0)
        OR (tipo = 'AJUSTE_CONTEO' AND cantidad <> 0)
        OR (tipo IN ('ENTRADA_COMPRA', 'ENTRADA_DEVOLUCION_PRESTAMO') AND cantidad > 0)
        OR (tipo IN ('SALIDA_VENTA_PRESENCIAL', 'SALIDA_PRESTAMO',
                     'SALIDA_MERMA', 'SALIDA_USO_INTERNO') AND cantidad < 0)
    ),

    -- US-08 requires a motive on a count adjustment; US-07 requires a written
    -- motive on an annulment. Manual exits carry their motive in tipo.
    CONSTRAINT ck_movimiento_motivo CHECK (
        (tipo <> 'AJUSTE_CONTEO' AND movimiento_anulado_id IS NULL)
        OR (motivo IS NOT NULL AND length(btrim(motivo)) > 0)
    ),

    CONSTRAINT ck_movimiento_costo_unitario
        CHECK (costo_unitario IS NULL OR costo_unitario >= 0),
    CONSTRAINT ck_movimiento_costo_promedio
        CHECK (costo_promedio_resultante IS NULL OR costo_promedio_resultante >= 0)
);

-- Rule 3: idempotency is guaranteed by a database index, not by code.
-- US-26 polls every five minutes per channel and runs can overlap (a slow
-- pass, a US-22 retry, an application restart). Two transactions both SELECT
-- the key, both see zero rows and both INSERT: nothing serialises them except
-- this index. With it, the second transaction fails on the constraint and the
-- service swallows it as "already processed" -- the difference between
-- discounting one unit and discounting two, on a table where no DELETE can
-- undo the mistake.
-- Partial because most E1-E4 movements have no external source; this keeps the
-- index small and states that the rule applies only to what comes from outside.
CREATE UNIQUE INDEX ux_movimiento_clave_idempotencia
    ON movimiento (clave_idempotencia) WHERE clave_idempotencia IS NOT NULL;

-- US-07: "a movement already annulled cannot be annulled again", enforced by
-- the schema rather than by a service check.
CREATE UNIQUE INDEX ux_movimiento_anulado
    ON movimiento (movimiento_anulado_id) WHERE movimiento_anulado_id IS NOT NULL;

-- US-09: a SKU may not have more than one initial inventory movement.
-- LIMITATION: this index does not by itself re-open the slot after an
-- annulment. The original row keeps movimiento_anulado_id NULL (it is the
-- REVERSAL that carries the pointer), so it stays in the index forever. No
-- partial index can express "at most one live row" when liveness depends on a
-- sibling row and the table is append-only. Redoing an initial inventory after
-- annulling it therefore needs this index replaced in a later migration --
-- dropping an index is a new migration, not an edit to this one.
CREATE UNIQUE INDEX ux_movimiento_inventario_inicial
    ON movimiento (sku_id)
    WHERE tipo = 'INVENTARIO_INICIAL' AND movimiento_anulado_id IS NULL;

-- US-17: one exit movement per loan. If it is annulled the loan is void and a
-- new prestamo is created, so this one has no reopening problem.
CREATE UNIQUE INDEX ux_movimiento_prestamo_salida
    ON movimiento (prestamo_id)
    WHERE prestamo_id IS NOT NULL AND tipo = 'SALIDA_PRESTAMO'
      AND movimiento_anulado_id IS NULL;

-- Stock computation and the running balance of the history (US-06, US-36).
-- The most used index in the system.
CREATE INDEX ix_movimiento_sku_fecha ON movimiento (sku_id, ocurrido_en);
-- US-36 and US-15 filters.
CREATE INDEX ix_movimiento_tipo ON movimiento (tipo);
CREATE INDEX ix_movimiento_canal_fecha ON movimiento (canal_origen, ocurrido_en);
-- US-12: annulling a confirmed documento generates the inverse of every line.
CREATE INDEX ix_movimiento_linea_doc ON movimiento (linea_doc_id) WHERE linea_doc_id IS NOT NULL;
-- US-19: account statement per third party.
CREATE INDEX ix_movimiento_prestamo ON movimiento (prestamo_id) WHERE prestamo_id IS NOT NULL;
CREATE INDEX ix_movimiento_prestamo_cierre ON movimiento (prestamo_cierre_id) WHERE prestamo_cierre_id IS NOT NULL;
CREATE INDEX ix_movimiento_usuario ON movimiento (usuario_id);

-- Rule 1 and rule 2, made structural. A rule that only lives in the service
-- layer is broken the day someone writes a @Modifying query or opens psql.
CREATE OR REPLACE FUNCTION fn_movimiento_append_only() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION
        'movimiento is append-only: % rejected (id=%). Correct with an inverse row.',
        TG_OP, OLD.id;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_movimiento_append_only
    BEFORE UPDATE OR DELETE ON movimiento
    FOR EACH ROW EXECUTE FUNCTION fn_movimiento_append_only();
