-- US-35: credential-based access with two differentiated roles.
-- Every movimiento row is attributed to the usuario that produced it, so this
-- table has to exist before the ledger.

CREATE TABLE usuario (
    id              UUID         PRIMARY KEY,
    username        VARCHAR(60)  NOT NULL,
    password_hash   VARCHAR(120) NOT NULL,
    nombre          VARCHAR(120) NOT NULL,
    rol             VARCHAR(20)  NOT NULL,
    activo          BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en  TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- Fixed by US-35. Not a configuration table: unlike the external order
    -- state mapping, these two roles are part of the specification.
    CONSTRAINT ck_usuario_rol CHECK (rol IN ('OPERADOR', 'CONSULTOR'))
);

-- Case-insensitive uniqueness so "Mauricio" and "mauricio" cannot become
-- two separate accounts attributing movements to two different people.
CREATE UNIQUE INDEX ux_usuario_username ON usuario (lower(username));
