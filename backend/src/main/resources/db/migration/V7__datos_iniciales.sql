-- The three sales channels, inactive so that nothing attempts to synchronise
-- before E5 exists. Commission and default cap are configured by the user.
INSERT INTO canal (id, codigo, nombre, comision_porcentaje, tope_por_defecto, activo) VALUES
    ('11111111-1111-4111-8111-111111111111', 'WEB',       'Pagina web',       0, NULL, FALSE),
    ('22222222-2222-4222-8222-222222222222', 'FALABELLA', 'Falabella Seller', 0, NULL, FALSE),
    ('33333333-3333-4333-8333-333333333333', 'RIPLEY',    'Ripley Mirakl',    0, NULL, FALSE);

-- No seed user on purpose: a known password hash must not live inside a
-- versioned, immutable migration. The first usuario is created by a startup
-- command.
