-- US-22: the retry schedule.
--
-- US-21 shipped without these on purpose: it did not retry, so carrying the
-- columns would have been scope it never used. Migrations are never edited, so
-- the schedule arrives in its own file.

-- How many attempts this message has already cost.
ALTER TABLE envio ADD COLUMN intentos INTEGER NOT NULL DEFAULT 0;

-- When the worker may take it again. A message enqueued now is due now; a
-- failed one is pushed into the future by a growing wait.
ALTER TABLE envio ADD COLUMN proximo_intento_en TIMESTAMPTZ NOT NULL DEFAULT now();

ALTER TABLE envio ADD CONSTRAINT ck_envio_intentos CHECK (intentos >= 0);

-- The worker's query changes shape: what is DUE, not merely what is pending.
DROP INDEX ix_envio_pendiente;
CREATE INDEX ix_envio_vencido
    ON envio (proximo_intento_en) WHERE estado = 'PENDIENTE';

-- El panel lista los fallidos por fecha; sin esto es un recorrido de la tabla
-- entera cada vez que alguien lo abre.
CREATE INDEX ix_envio_fallido ON envio (actualizado_en) WHERE estado = 'FALLIDO';
