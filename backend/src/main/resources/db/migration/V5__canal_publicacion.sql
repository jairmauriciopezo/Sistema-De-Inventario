-- Channel configuration and the per-SKU publication record.
-- Scope note: the retry queue (US-22), the push log (US-21) and the external
-- state mapping (US-27) belong to E5/E6 and are NOT created here.

CREATE TABLE canal (
    id                      UUID          PRIMARY KEY,
    codigo                  VARCHAR(20)   NOT NULL,
    nombre                  VARCHAR(60)   NOT NULL,
    -- US-25: each channel charges a different commission.
    comision_porcentaje     NUMERIC(5, 2) NOT NULL DEFAULT 0,
    -- US-20: default cap applied to SKUs without one of their own.
    tope_por_defecto        INTEGER,
    activo                  BOOLEAN       NOT NULL DEFAULT FALSE,
    creado_en               TIMESTAMPTZ   NOT NULL DEFAULT now(),
    actualizado_en          TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT ux_canal_codigo UNIQUE (codigo),
    CONSTRAINT ck_canal_comision CHECK (comision_porcentaje >= 0 AND comision_porcentaje <= 100),
    CONSTRAINT ck_canal_tope CHECK (tope_por_defecto IS NULL OR tope_por_defecto >= 0)
);

CREATE TABLE publicacion (
    id                          UUID           PRIMARY KEY,
    sku_id                      UUID           NOT NULL REFERENCES sku (id),
    canal_id                    UUID           NOT NULL REFERENCES canal (id),
    -- Rule 11 / US-23: each channel keeps its own external code, untouched.
    sku_externo                 VARCHAR(120),
    -- NULL means "fall back to canal.tope_por_defecto" (US-20).
    tope                        INTEGER,
    reserva                     INTEGER        NOT NULL DEFAULT 0,
    precio                      NUMERIC(12, 2),
    -- NOT the published quantity. Rule 4 says the published quantity is
    -- CALCULATED as min(tope, stock_real - reserva) and never stored; this
    -- column records only what we last pushed to the platform, which is what
    -- rule 5 needs to decide whether anything has to be sent at all.
    ultima_cantidad_enviada     INTEGER,
    activo                      BOOLEAN        NOT NULL DEFAULT TRUE,
    creado_en                   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    actualizado_en              TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT ux_publicacion_sku_canal UNIQUE (sku_id, canal_id),
    CONSTRAINT ck_publicacion_tope CHECK (tope IS NULL OR tope >= 0),
    CONSTRAINT ck_publicacion_reserva CHECK (reserva >= 0),
    CONSTRAINT ck_publicacion_precio CHECK (precio IS NULL OR precio >= 0)
);

-- Within a channel an external code points to exactly one SKU, otherwise US-26
-- could not resolve which SKU an order line discounts. Partial because US-23
-- treats "no external code yet" as a valid, reportable state.
CREATE UNIQUE INDEX ux_publicacion_canal_sku_externo
    ON publicacion (canal_id, sku_externo) WHERE sku_externo IS NOT NULL;

CREATE INDEX ix_publicacion_sku ON publicacion (sku_id);
