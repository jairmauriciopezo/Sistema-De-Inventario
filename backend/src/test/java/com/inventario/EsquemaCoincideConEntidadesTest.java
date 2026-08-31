package com.inventario;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Boots the context against a real PostgreSQL 16 instance with
 * {@code hibernate.ddl-auto=validate}: Flyway builds the schema, Hibernate then
 * refuses to start if any entity disagrees with it. Guards against the two
 * halves of the model drifting apart on the next migration.
 */
@SpringBootTest
class EsquemaCoincideConEntidadesTest {

    @Test
    void elContextoArrancaYHibernateValidaElEsquema() {
        // The assertion is the context starting at all.
    }
}
