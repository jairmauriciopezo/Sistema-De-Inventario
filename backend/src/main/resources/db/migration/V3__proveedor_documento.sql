-- E3: goods receipt. proveedor -> documento -> linea_doc, plus the supplier
-- code memory of US-13.

CREATE TABLE proveedor (
    id              UUID         PRIMARY KEY,
    razon_social    VARCHAR(200) NOT NULL,
    ruc             VARCHAR(11)  NOT NULL,
    activo          BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en  TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- US-14: "El RUC es unico en el sistema".
    CONSTRAINT ux_proveedor_ruc UNIQUE (ruc)
);

CREATE TABLE documento (
    id                  UUID         PRIMARY KEY,
    proveedor_id        UUID         NOT NULL REFERENCES proveedor (id),
    tipo_documento      VARCHAR(20)  NOT NULL,
    -- Full serie plus correlativo as printed by the supplier, e.g. F001-00234.
    numero              VARCHAR(60)  NOT NULL,
    fecha_emision       DATE         NOT NULL,
    estado              VARCHAR(20)  NOT NULL DEFAULT 'BORRADOR',
    archivo_url         VARCHAR(500),
    creado_por_id       UUID         NOT NULL REFERENCES usuario (id),
    confirmado_por_id   UUID         REFERENCES usuario (id),
    confirmado_en       TIMESTAMPTZ,
    creado_en           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT ck_documento_tipo
        CHECK (tipo_documento IN ('GUIA', 'FACTURA', 'BOLETA')),
    -- US-11 draft / US-12 confirm / US-12 void. A documento is a form, not a
    -- ledger entry, so it may be updated; only movimiento is append-only.
    CONSTRAINT ck_documento_estado
        CHECK (estado IN ('BORRADOR', 'CONFIRMADO', 'ANULADO')),
    CONSTRAINT ck_documento_confirmacion
        CHECK ((estado = 'BORRADOR') OR (confirmado_en IS NOT NULL AND confirmado_por_id IS NOT NULL)),

    -- US-11: "No se admiten dos documentos con el mismo numero para el mismo
    -- proveedor". Scoped by tipo_documento as well: numero carries the full
    -- serie, but small suppliers number guias by hand and the serie prefix
    -- separating a guia from a factura is the emitter's convention, not
    -- something this database can rely on.
    CONSTRAINT ux_documento_proveedor_tipo_numero
        UNIQUE (proveedor_id, tipo_documento, numero)
);

CREATE INDEX ix_documento_proveedor_fecha ON documento (proveedor_id, fecha_emision DESC);
CREATE INDEX ix_documento_estado ON documento (estado);

CREATE TABLE linea_doc (
    id                      UUID           PRIMARY KEY,
    documento_id            UUID           NOT NULL REFERENCES documento (id) ON DELETE CASCADE,
    numero_linea            INTEGER        NOT NULL,
    -- Nullable on purpose: US-12 forbids CONFIRMING a documento whose lines
    -- have no SKU, not drafting one. US-11 and US-34 both need the incomplete
    -- draft to exist.
    sku_id                  UUID           REFERENCES sku (id),
    codigo_proveedor        VARCHAR(60),
    descripcion_original    TEXT,
    cantidad                INTEGER        NOT NULL,
    costo_unitario          NUMERIC(12, 2) NOT NULL,
    creado_en               TIMESTAMPTZ    NOT NULL DEFAULT now(),
    actualizado_en          TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT ck_linea_doc_cantidad CHECK (cantidad > 0),
    CONSTRAINT ck_linea_doc_costo CHECK (costo_unitario >= 0),
    CONSTRAINT ck_linea_doc_numero CHECK (numero_linea > 0),
    CONSTRAINT ux_linea_doc_documento_numero UNIQUE (documento_id, numero_linea)
);

CREATE INDEX ix_linea_doc_sku ON linea_doc (sku_id) WHERE sku_id IS NOT NULL;

-- US-13: remember which code each supplier uses for a SKU.
CREATE TABLE mapeo_codigo_proveedor (
    id                  UUID         PRIMARY KEY,
    proveedor_id        UUID         NOT NULL REFERENCES proveedor (id),
    codigo_proveedor    VARCHAR(60)  NOT NULL,
    sku_id              UUID         NOT NULL REFERENCES sku (id),
    usuario_id          UUID         NOT NULL REFERENCES usuario (id),
    creado_en           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- One supplier code resolves to exactly one SKU. US-13 says a correction
    -- REPLACES the previous relation, so this is the conflict target of an
    -- upsert, never a second row.
    -- Note there is deliberately no unique constraint on (proveedor_id, sku_id):
    -- a supplier may name the same SKU with more than one code and all of them
    -- must keep resolving.
    CONSTRAINT ux_mapeo_proveedor_codigo UNIQUE (proveedor_id, codigo_proveedor)
);

CREATE INDEX ix_mapeo_sku ON mapeo_codigo_proveedor (sku_id);
