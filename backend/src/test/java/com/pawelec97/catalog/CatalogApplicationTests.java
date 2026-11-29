package com.pawelec97.catalog;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Smoke test: kontekst Springa startuje na prawdziwej bazie (Flyway + walidacja schematu JPA). */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CatalogApplicationTests {

    @Test
    void contextLoads() {
    }
}
