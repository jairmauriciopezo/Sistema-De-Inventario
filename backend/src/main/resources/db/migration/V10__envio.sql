-- US-21: the outbound stock queue and the record of what was sent.
--
-- Rule 6: stock travels one way only, from this system to the platforms. There
-- is no inbound stock here and there must never be one.
--
-- Rule 4: no published quantity is stored. `cantidad` is the value the platform
-- has to be TOLD, computed at enqueue time from min(tope, stock - reserva). It
-- is a message, not a stock figure, and nothing reads it back as stock.
--
-- Scope note: the retry schedule and the manual resend are US-22 and are NOT
-- created here. A failed envio in US-21 stays failed.

CREATE TABLE envio (
    id                  UUID          PRIMARY KEY,
    publicacion_id      UUID          NOT NULL REFERENCES publicacion (id),
    -- US-21: "valor anterior, valor nuevo". Anterior is NULL the first time:
    -- the channel had never been told anything about this SKU.
    cantidad_anterior   INTEGER,
    cantidad            INTEGER       NOT NULL,
    estado              VARCHAR(20)   NOT NULL,
    -- US-21: "resultado". Only set once the attempt actually happened.
    enviado_en          TIMESTAMPTZ,
    ultimo_error        TEXT,
    creado_en           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    actualizado_en      TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT ck_envio_estado CHECK (estado IN ('PENDIENTE', 'ENVIADO', 'FALLIDO')),
    CONSTRAINT ck_envio_cantidad CHECK (cantidad >= 0)
);

-- Rule 5, enforced by the database and not by code: a SKU that moves three
-- times in one minute owes the channel ONE message carrying the final value,
-- not three. Enqueueing updates the pending row instead of adding another, and
-- this index makes the alternative impossible.
CREATE UNIQUE INDEX ux_envio_pendiente_por_publicacion
    ON envio (publicacion_id) WHERE estado = 'PENDIENTE';

-- The worker's own query: what is still owed, oldest first.
CREATE INDEX ix_envio_pendiente ON envio (creado_en) WHERE estado = 'PENDIENTE';

CREATE INDEX ix_envio_publicacion ON envio (publicacion_id);
