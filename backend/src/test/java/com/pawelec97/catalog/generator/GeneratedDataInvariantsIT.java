package com.pawelec97.catalog.generator;

import static org.assertj.core.api.Assertions.assertThat;

import com.pawelec97.catalog.TestcontainersConfiguration;
import com.pawelec97.catalog.product.domain.Ean13;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Niezmienniki danych po generatorze (SC-004, quickstart.md §3) na małym zbiorze z
 * src/test/resources/config/application.yml. Te same zapytania można puścić na pełnych danych.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class GeneratedDataInvariantsIT {

    /** Efektywne atrybuty liścia: przypisania z przodków (prefiks ścieżki), wymagany = OR po ścieżce. */
    private static final String EFFECTIVE = """
            SELECT c.id AS category_id, ca.attribute_id, bool_or(ca.required) AS required
            FROM category c
            JOIN category anc ON c.path LIKE anc.path || '%'
            JOIN category_attribute ca ON ca.category_id = anc.id
            WHERE c.is_leaf
            GROUP BY c.id, ca.attribute_id
            """;

    /** Odpowiednik AttributeValueRules.isFilled w SQL — tylko do weryfikacji. */
    private static final String FILLED = """
            SELECT DISTINCT product_id, attribute_id
            FROM product_attribute_value
            WHERE value_bool IS NOT NULL OR value_num IS NOT NULL OR dict_value_id IS NOT NULL
               OR value_text ~ '[^[:space:]]'
            """;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void dataIsGeneratedInBothStatuses() {
        assertThat(count("SELECT count(*) FROM product")).isEqualTo(1000);
        assertThat(count("SELECT count(*) FROM product WHERE status = 'ACTIVE'")).isPositive();
        assertThat(count("SELECT count(*) FROM product WHERE status = 'DRAFT' AND required_filled < required_total"))
                .isPositive();
        assertThat(count("SELECT count(*) FROM product_attribute_value")).isPositive();
    }

    @Test
    void storedCompletenessMatchesValuesAndEffectiveAttributes() {
        long mismatches = count("""
                WITH eff AS (%s), filled AS (%s),
                recomputed AS (
                    SELECT p.id, p.required_filled, p.required_total,
                           count(e.attribute_id) FILTER (WHERE e.required) AS total,
                           count(f.attribute_id) FILTER (WHERE e.required) AS filled
                    FROM product p
                    LEFT JOIN eff e ON e.category_id = p.category_id
                    LEFT JOIN filled f ON f.product_id = p.id AND f.attribute_id = e.attribute_id
                    GROUP BY p.id)
                SELECT count(*) FROM recomputed
                WHERE total <> required_total OR filled <> required_filled
                """.formatted(EFFECTIVE, FILLED));
        assertThat(mismatches).isZero();
    }

    @Test
    void attributeNamesAreUnique() {
        assertThat(count("SELECT count(*) - count(DISTINCT name) FROM attribute")).isZero();
    }

    @Test
    void activeProductsAreComplete() {
        assertThat(count("SELECT count(*) FROM product WHERE status = 'ACTIVE' AND required_filled <> required_total"))
                .isZero();
    }

    @Test
    void valuesBelongToProductCategoryAndRespectSingleValue() {
        assertThat(count("""
                WITH eff AS (%s)
                SELECT count(*) FROM product_attribute_value v
                JOIN product p ON p.id = v.product_id
                LEFT JOIN eff e ON e.category_id = p.category_id AND e.attribute_id = v.attribute_id
                WHERE e.attribute_id IS NULL
                """.formatted(EFFECTIVE))).isZero();
        assertThat(count("""
                SELECT count(*) FROM (
                    SELECT v.product_id, v.attribute_id FROM product_attribute_value v
                    JOIN attribute a ON a.id = v.attribute_id AND NOT a.multi_value
                    GROUP BY v.product_id, v.attribute_id HAVING count(*) > 1) x
                """)).isZero();
    }

    @Test
    void productsAreOnlyInLeaves() {
        assertThat(count("SELECT count(*) FROM product p JOIN category c ON c.id = p.category_id WHERE NOT c.is_leaf"))
                .isZero();
    }

    @Test
    void eansAreValidEan13() {
        List<String> eans = jdbc.queryForList("SELECT ean FROM product", String.class);
        assertThat(eans).allMatch(Ean13::isValid);
    }

    @Test
    void dictionaryHasNoDuplicatesAfterNormalization() {
        assertThat(count("""
                SELECT count(*) FROM (SELECT 1 FROM dictionary_value
                GROUP BY dictionary_id, normalized_value HAVING count(*) > 1) x
                """)).isZero();
    }

    @Test
    void optionalAttributeIsNeverAssignedBelowRequiredOne() {
        assertThat(count("""
                SELECT count(*) FROM category_attribute opt
                JOIN category c ON c.id = opt.category_id
                JOIN category anc ON c.path LIKE anc.path || '%' AND anc.id <> c.id
                JOIN category_attribute req ON req.category_id = anc.id
                     AND req.attribute_id = opt.attribute_id AND req.required
                WHERE NOT opt.required
                """)).isZero();
    }

    private long count(String sql) {
        Long result = jdbc.queryForObject(sql, Long.class);
        return result == null ? 0 : result;
    }
}
