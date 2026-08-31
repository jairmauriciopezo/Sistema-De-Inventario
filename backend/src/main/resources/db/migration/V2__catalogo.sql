-- E1: catalogue. One producto groups the SKUs that share producto_codigo,
-- nombre and marca (US-02); each row of the import template becomes one sku.

CREATE TABLE producto (
    id                  UUID         PRIMARY KEY,
    codigo              VARCHAR(60)  NOT NULL,
    nombre              VARCHAR(200) NOT NULL,
    marca               VARCHAR(120),
    -- US-03: every variant of a producto shares the same image, so the three
    -- rendered sizes live here and not on sku.
    foto_original_url   VARCHAR(500),
    foto_1000_url       VARCHAR(500),
    foto_400_url        VARCHAR(500),
    activo              BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT ux_producto_codigo UNIQUE (codigo)
);

CREATE TABLE sku (
    id              UUID         PRIMARY KEY,
    producto_id     UUID         NOT NULL REFERENCES producto (id),
    sku             VARCHAR(60)  NOT NULL,
    upc             VARCHAR(20),
    variante_nombre VARCHAR(60),
    variante_valor  VARCHAR(120),
    activo          BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en  TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- The internal key. US-02 rejects a file with a repeated SKU; US-05
    -- validates it as unique on save.
    CONSTRAINT ux_sku_sku UNIQUE (sku)
);

-- US-02: a variante_valor may not repeat inside the same producto_codigo.
-- NULLS NOT DISTINCT (PostgreSQL 15+) is what makes this correct for products
-- without variants: a plain UNIQUE treats every NULL as distinct and would
-- happily accept two variant-less rows under the same producto.
CREATE UNIQUE INDEX ux_sku_producto_variante
    ON sku (producto_id, variante_valor) NULLS NOT DISTINCT;

-- Deliberately NOT unique. The UPC is the scanning key, not the identity key:
--   * US-02 raises a NON-BLOCKING warning when two SKUs share a UPC,
--   * US-16 and US-31 require showing a chooser when a scan matches several.
-- A unique constraint would turn all three acceptance criteria into failures.
-- Partial because many SKUs arrive without a barcode and there is no reason to
-- index them.
CREATE INDEX ix_sku_upc ON sku (upc) WHERE upc IS NOT NULL;

CREATE INDEX ix_sku_producto ON sku (producto_id);
