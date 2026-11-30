package com.pawelec97.catalog.dictionary;

import static org.assertj.core.api.Assertions.assertThat;

import com.pawelec97.catalog.TestcontainersConfiguration;
import com.pawelec97.catalog.dictionary.DictionaryService.DictionaryValueRef;
import com.pawelec97.catalog.product.domain.AttributeValue;
import com.pawelec97.catalog.product.domain.ProductStatus;
import com.pawelec97.catalog.product.service.ProductCommand;
import com.pawelec97.catalog.product.service.ProductService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Słownik bez duplikatów (US4). Bez transakcji testowej — test równoczesności potrzebuje dwóch
 * prawdziwych, zatwierdzanych transakcji; dane sprzątane po każdym teście (id od 910 000).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DictionaryServiceIT {

    static final long DICTIONARY = 910001;
    static final long LEAF = 910001;
    static final long PUBLISHER = 910001;
    static final long GAME_PUBLISHER = 910002;

    @Autowired
    DictionaryService dictionaries;

    @Autowired
    ProductService products;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void fixture() {
        jdbc.update("INSERT INTO dictionary (id, name) VALUES (910001, 'Wydawcy testowi')");
        jdbc.update("INSERT INTO category (id, parent_id, name, path, full_name_path, is_leaf) "
                + "VALUES (910001, NULL, 'Test', '/910001/', 'Test', true)");
        jdbc.update("""
                INSERT INTO attribute (id, code, name, type, multi_value, dictionary_id) VALUES
                  (910001, 'PUBLISHER_T', 'Wydawnictwo', 'DICTIONARY', false, 910001),
                  (910002, 'GAME_PUBLISHER_T', 'Wydawca gry', 'DICTIONARY', false, 910001)
                """);
        jdbc.update("INSERT INTO category_attribute (category_id, attribute_id, required) "
                + "VALUES (910001, 910001, false), (910001, 910002, false)");
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM product WHERE category_id = 910001");
        jdbc.update("DELETE FROM category_attribute WHERE category_id = 910001");
        jdbc.update("DELETE FROM attribute WHERE id IN (910001, 910002)");
        jdbc.update("DELETE FROM category WHERE id = 910001");
        jdbc.update("DELETE FROM dictionary_value WHERE dictionary_id = 910001");
        jdbc.update("DELETE FROM dictionary WHERE id = 910001");
    }

    @Test
    void valueDifferingOnlyInCaseOrSpacesReturnsExistingEntry() {
        DictionaryValueRef first = dictionaries.addValue(DICTIONARY, "Wydawnictwo Znak");
        DictionaryValueRef second = dictionaries.addValue(DICTIONARY, "  wydawnictwo   ZNAK ");

        assertThat(first.created()).isTrue();
        assertThat(second.created()).isFalse();
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second.value()).isEqualTo("Wydawnictwo Znak");   // postać z pierwszego dodania
        assertThat(countValues()).isEqualTo(1);
    }

    @Test
    void valueIsUsableByEveryAttributeOfTheDictionary() {
        long valueId = dictionaries.addValue(DICTIONARY, "Rebel").id();

        products.save(new ProductCommand(null, null, "5901234123457", "Gra i książka", LEAF, ProductStatus.DRAFT,
                Map.of(PUBLISHER, List.of(AttributeValue.ofDictValue(valueId)),
                        GAME_PUBLISHER, List.of(AttributeValue.ofDictValue(valueId)))));

        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM product_attribute_value WHERE dict_value_id = ?", Long.class, valueId))
                .isEqualTo(2);
    }

    @Test
    void concurrentAddOfSameValueCreatesExactlyOneEntry() throws Exception {
        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<DictionaryValueRef>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                String variant = i % 2 == 0 ? "Nasza Księgarnia" : "  nasza   KSIĘGARNIA ";
                results.add(pool.submit(() -> {
                    start.await();
                    return dictionaries.addValue(DICTIONARY, variant);
                }));
            }
            start.countDown();

            List<DictionaryValueRef> refs = new ArrayList<>();
            for (Future<DictionaryValueRef> result : results) {
                refs.add(result.get());
            }
            assertThat(refs).extracting(DictionaryValueRef::id).containsOnly(refs.getFirst().id());
            assertThat(refs).filteredOn(DictionaryValueRef::created).hasSize(1);
            assertThat(countValues()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private long countValues() {
        return jdbc.queryForObject("SELECT count(*) FROM dictionary_value WHERE dictionary_id = ?",
                Long.class, DICTIONARY);
    }
}
