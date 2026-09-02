package com.inventario;

import jakarta.annotation.PostConstruct;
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

    private static final String SUFIJO_EXIGIDO = "_test";

    private final JdbcTemplate jdbcTemplate;

    public LimpiezaDeDatos(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * The real safeguard, and it lives here rather than in a config file
     * because this is where the destructive statement is: whatever profile the
     * suite was launched with, and from Maven or from an IDE, nothing empties a
     * database that is not the test one.
     *
     * <p>This class once truncated the development database because the tests
     * inherited its datasource. Checking at the point of damage is what makes
     * that impossible to repeat by accident.
     */
    @PostConstruct
    void exigirBaseDeTests() {
        String base = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
        if (base == null || !base.endsWith(SUFIJO_EXIGIDO)) {
            throw new IllegalStateException(
                    "Los tests vacían las tablas y apuntan a la base '" + base + "', "
                            + "que no termina en '" + SUFIJO_EXIGIDO + "'. Se aborta antes de borrar nada. "
                            + "Crea la base con: createdb -O inventario inventario_test");
        }
    }

    public void todo() {
        jdbcTemplate.execute("""
                TRUNCATE envio, movimiento, publicacion, prestamo_cierre, prestamo, tercero,
                         mapeo_codigo_proveedor, linea_doc, documento, proveedor,
                         sku, producto, usuario
                RESTART IDENTITY CASCADE
                """);

        // canal no se trunca: lo siembra la migración V7 y truncarlo dejaría al
        // sistema sin canales. Pero es configuración mutable (US-20 fija tope y
        // comisión, y varios tests lo activan), así que se devuelve a lo que la
        // migración dejó. Sin esto un canal activado por un test se filtra al
        // siguiente y lo hace fallar por algo que ese test nunca tocó.
        jdbcTemplate.update("""
                UPDATE canal SET comision_porcentaje = 0, tope_por_defecto = NULL, activo = FALSE
                """);
    }
}
