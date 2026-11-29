package com.pawelec97.catalog.dictionary;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dodawanie wartości do słownika z formularza (FR-007, FR-008, research R7).
 * {@code INSERT … ON CONFLICT DO NOTHING} na UNIQUE (dictionary_id, normalized_value): przy dwóch
 * równoczesnych dodaniach drugi INSERT czeka na pierwszy i nic nie wstawia, a następny SELECT
 * (READ COMMITTED) widzi już zatwierdzony wiersz — w słowniku jest dokładnie jedna pozycja.
 * „Najpierw SELECT, potem INSERT” miałoby wyścig między tymi dwoma krokami.
 *
 * <p>Id z {@code nextval}: wartości słownika powstają tylko tu i w generatorze (nie przez JPA),
 * więc nie kolidują z pulą id rezerwowaną przez Hibernate.
 */
@Service
public class DictionaryService {

    static final int VALUE_MAX = 255;

    private final JdbcTemplate jdbc;

    public DictionaryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record DictionaryValueRef(long id, String value, boolean created) {
    }

    /** Zwraca nową albo istniejącą (równą po normalizacji) pozycję słownika. */
    @Transactional
    public DictionaryValueRef addValue(long dictionaryId, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new IllegalArgumentException("Dictionary value must not be blank");
        }
        String value = rawValue.strip();
        if (value.length() > VALUE_MAX) {
            throw new IllegalArgumentException("Dictionary value longer than " + VALUE_MAX);
        }
        String normalized = DictionaryNormalizer.normalize(value);

        List<Long> inserted = jdbc.queryForList("""
                INSERT INTO dictionary_value (id, dictionary_id, value, normalized_value)
                VALUES (nextval('dictionary_value_seq'), ?, ?, ?)
                ON CONFLICT (dictionary_id, normalized_value) DO NOTHING
                RETURNING id
                """, Long.class, dictionaryId, value, normalized);
        if (!inserted.isEmpty()) {
            return new DictionaryValueRef(inserted.getFirst(), value, true);
        }
        return jdbc.queryForObject("""
                SELECT id, value FROM dictionary_value WHERE dictionary_id = ? AND normalized_value = ?
                """, (rs, i) -> new DictionaryValueRef(rs.getLong("id"), rs.getString("value"), false),
                dictionaryId, normalized);
    }
}
