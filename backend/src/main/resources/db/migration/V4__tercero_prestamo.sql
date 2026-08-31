-- E4: third parties and loans.

CREATE TABLE tercero (
    id                      UUID         PRIMARY KEY,
    nombre                  VARCHAR(200) NOT NULL,
    documento_identidad     VARCHAR(20),
    telefono                VARCHAR(30),
    activo                  BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Partial: US-17 allows creating a tercero inline from the loan screen, where
-- an ID number is not always at hand. nombre is deliberately not unique --
-- two different people may share a name.
CREATE UNIQUE INDEX ux_tercero_documento
    ON tercero (documento_identidad) WHERE documento_identidad IS NOT NULL;

CREATE INDEX ix_tercero_nombre ON tercero (lower(nombre));

CREATE TABLE prestamo (
    id          UUID        PRIMARY KEY,
    tercero_id  UUID        NOT NULL REFERENCES tercero (id),
    sku_id      UUID        NOT NULL REFERENCES sku (id),
    cantidad    INTEGER     NOT NULL,
    usuario_id  UUID        NOT NULL REFERENCES usuario (id),
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT ck_prestamo_cantidad CHECK (cantidad > 0)
);

-- There is no estado column on purpose. US-18 admits partial closing, so a
-- boolean would lie; outstanding = cantidad - SUM(prestamo_cierre.cantidad).
-- That derivation drives both the pending list of US-17 and the "a closed loan
-- disappears from the pending list" criterion of US-18.
CREATE INDEX ix_prestamo_tercero ON prestamo (tercero_id);
CREATE INDEX ix_prestamo_sku ON prestamo (sku_id);

CREATE TABLE prestamo_cierre (
    id                  UUID           PRIMARY KEY,
    prestamo_id         UUID           NOT NULL REFERENCES prestamo (id),
    tipo_cierre         VARCHAR(30)    NOT NULL,
    cantidad            INTEGER        NOT NULL,
    -- DEVOLUCION_MISMO only: back to sellable stock or written off.
    destino             VARCHAR(20),
    -- ENTREGA_OTRO only: the SKU received in exchange and its cost.
    sku_recibido_id     UUID           REFERENCES sku (id),
    costo_recibido      NUMERIC(12, 2),
    -- PAGO_EFECTIVO only: no goods come back, the loan is reclassified as a
    -- sale for this amount.
    monto_pagado        NUMERIC(12, 2),
    usuario_id          UUID           NOT NULL REFERENCES usuario (id),
    creado_en           TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT ck_prestamo_cierre_cantidad CHECK (cantidad > 0),
    CONSTRAINT ck_prestamo_cierre_tipo
        CHECK (tipo_cierre IN ('DEVOLUCION_MISMO', 'ENTREGA_OTRO', 'PAGO_EFECTIVO')),
    CONSTRAINT ck_prestamo_cierre_destino
        CHECK (destino IS NULL OR destino IN ('VENDIBLE', 'MERMA')),

    -- The three branches of US-18 are mutually exclusive; each one requires its
    -- own columns and forbids the others.
    CONSTRAINT ck_prestamo_cierre_coherencia CHECK (
        (tipo_cierre = 'DEVOLUCION_MISMO'
            AND destino IS NOT NULL
            AND sku_recibido_id IS NULL AND costo_recibido IS NULL AND monto_pagado IS NULL)
        OR (tipo_cierre = 'ENTREGA_OTRO'
            AND sku_recibido_id IS NOT NULL AND costo_recibido IS NOT NULL
            AND destino IS NULL AND monto_pagado IS NULL)
        OR (tipo_cierre = 'PAGO_EFECTIVO'
            AND monto_pagado IS NOT NULL
            AND destino IS NULL AND sku_recibido_id IS NULL AND costo_recibido IS NULL)
    ),
    CONSTRAINT ck_prestamo_cierre_costo CHECK (costo_recibido IS NULL OR costo_recibido >= 0),
    CONSTRAINT ck_prestamo_cierre_monto CHECK (monto_pagado IS NULL OR monto_pagado >= 0)
);

-- NOTE: "the sum of closures may not exceed prestamo.cantidad" spans rows and
-- is not expressible as a CHECK. It is enforced in the service layer with
-- SELECT ... FOR UPDATE on prestamo. This is the only invariant of this schema
-- that the database does not anchor by itself.
CREATE INDEX ix_prestamo_cierre_prestamo ON prestamo_cierre (prestamo_id);
