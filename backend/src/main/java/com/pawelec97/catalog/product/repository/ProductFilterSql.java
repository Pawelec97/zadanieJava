package com.pawelec97.catalog.product.repository;

import com.pawelec97.catalog.common.SqlLike;
import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.product.repository.ProductListCriteria.DictionaryFilter;
import com.pawelec97.catalog.product.repository.ProductListCriteria.Search;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Warunek {@code WHERE} listy produktów z kryteriów. Jedno źródło dla listy ({@link JdbcProductListRepository})
 * i dla zmiany masowej „wszystkie spełniające filtry” (004, research R2) — oba wyznaczają ten sam zbiór.
 * Wartości zawsze jako parametry.
 */
@Component
public class ProductFilterSql {

    private final NamedParameterJdbcTemplate jdbc;

    public ProductFilterSql(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Warunki filtrów łączone przez AND (FR-010); każdy filtr dodaje predykat i swoje parametry.
     * Fragment {@code " WHERE …"} (albo pusty) na aliasie {@code p} tabeli {@code product}.
     */
    public String where(ProductListCriteria criteria, MapSqlParameterSource params) {
        List<String> conditions = new ArrayList<>();

        switch (criteria.search()) {
            case null -> { }
            case Search.Name name -> {
                // Fragment w dowolnym miejscu (research R2): ILIKE + indeks GIN pg_trgm.
                // Znaki specjalne LIKE we frazie (%, _, \) traktujemy dosłownie.
                conditions.add("p.name ILIKE :namePattern ESCAPE '\\'");
                params.addValue("namePattern", SqlLike.contains(name.fragment()));
            }
            case Search.EanExact ean -> {
                conditions.add("p.ean = :ean");
                params.addValue("ean", ean.ean());
            }
            case Search.EanPrefix prefix -> {
                // Prefiks jako zakres po indeksie UNIQUE (research R3): LIKE przy kolacji en_US go nie użyje.
                conditions.add("p.ean >= :eanFrom");
                params.addValue("eanFrom", prefix.prefix());
                String upper = nextPrefix(prefix.prefix());
                if (upper != null) {
                    conditions.add("p.ean < :eanTo");
                    params.addValue("eanTo", upper);
                }
            }
        }

        if (criteria.categoryId() != null) {
            // Poddrzewo przez materialized path (research R4): kategoria i wszystkie jej potomki.
            // path ma kolację "C" — podzapytanie idzie po indeksie UNIQUE; '/' na końcu ścieżki sprawia,
            // że '/9/%' nie łapie '/90/'. Ścieżka to same cyfry i '/', więc nie wymaga escapowania.
            conditions.add("p.category_id IN (SELECT id FROM category WHERE path LIKE :categoryPath)");
            params.addValue("categoryPath", categoryPath(criteria.categoryId()) + "%");
        }

        if (criteria.status() != null) {
            conditions.add("p.status = :status");
            params.addValue("status", criteria.status().name());
        }

        if (criteria.dictionaryFilter() != null) {
            DictionaryFilter filter = criteria.dictionaryFilter();
            checkDictionaryFilter(filter);
            // EXISTS, nie JOIN (research R5): atrybut wielowartościowy nie mnoży wierszy; planer korzysta
            // z indeksu częściowego (attribute_id, dict_value_id, product_id) z migracji V3.
            conditions.add("""
                    EXISTS (SELECT 1 FROM product_attribute_value v
                            WHERE v.product_id = p.id AND v.attribute_id = :attributeId AND v.dict_value_id = :valueId)""");
            params.addValue("attributeId", filter.attributeId());
            params.addValue("valueId", filter.valueId());
        }

        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    /** Atrybut musi być słownikowy, a wartość — z jego słownika (contracts/api.md: kody błędów). */
    private void checkDictionaryFilter(DictionaryFilter filter) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT a.dictionary_id AS attribute_dictionary, dv.dictionary_id AS value_dictionary
                FROM attribute a
                LEFT JOIN dictionary_value dv ON dv.id = :valueId
                WHERE a.id = :attributeId
                """, new MapSqlParameterSource()
                .addValue("attributeId", filter.attributeId())
                .addValue("valueId", filter.valueId()));
        if (rows.isEmpty()) {
            throw ValidationException.of("attributeId", "NOT_FOUND");
        }
        Object attributeDictionary = rows.getFirst().get("attribute_dictionary");
        if (attributeDictionary == null) {
            throw ValidationException.of("attributeId", "NOT_DICTIONARY_ATTRIBUTE");
        }
        if (!attributeDictionary.equals(rows.getFirst().get("value_dictionary"))) {
            throw ValidationException.of("valueId", "VALUE_NOT_IN_DICTIONARY");
        }
    }

    private String categoryPath(long categoryId) {
        List<String> paths = jdbc.queryForList("SELECT path FROM category WHERE id = :id",
                new MapSqlParameterSource("id", categoryId), String.class);
        if (paths.isEmpty()) {
            throw ValidationException.of("categoryId", "NOT_FOUND");
        }
        return paths.getFirst();
    }

    /** Najmniejszy ciąg cyfr tej samej długości większy od prefiksu („5901299” → „5901300”); same 9 → brak. */
    static String nextPrefix(String digits) {
        String next = new BigInteger(digits).add(BigInteger.ONE).toString();
        if (next.length() > digits.length()) {
            return null;
        }
        return "0".repeat(digits.length() - next.length()) + next;
    }
}
