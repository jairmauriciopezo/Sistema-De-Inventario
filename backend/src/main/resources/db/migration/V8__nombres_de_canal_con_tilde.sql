-- The channel names seeded by V7 were written without accents. They are shown
-- to the user on every product ficha, so they get the accents Spanish needs.
--
-- V7 is not edited: a migration that has run anywhere is immutable, and this is
-- what a correction looks like -- a new file, not a changed one.
UPDATE canal SET nombre = 'Página web' WHERE codigo = 'WEB' AND nombre = 'Pagina web';
