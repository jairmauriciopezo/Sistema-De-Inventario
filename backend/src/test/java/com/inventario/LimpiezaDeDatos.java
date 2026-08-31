package com.inventario;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Empties the tables between tests.
 *
 * <p>Uses TRUNCATE and not DELETE on purpose: the append-only trigger of V6
 * rejects every DELETE on movimiento, cleanup included, which is precisely the
 * guarantee rule 1 asks for. TRUNCATE fires statement-level triggers only, so
 * it is the one way to reset the ledger for a test.
 */
@Component
public class LimpiezaDeDatos {

    private final JdbcTemplate jdbcTemplate;

    public LimpiezaDeDatos(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void todo() {
        jdbcTemplate.execute("""
                TRUNCATE movimiento, publicacion, prestamo_cierre, prestamo, tercero,
                         mapeo_codigo_proveedor, linea_doc, documento, proveedor,
                         sku, producto, usuario
                RESTART IDENTITY CASCADE
                """);
    }
}
