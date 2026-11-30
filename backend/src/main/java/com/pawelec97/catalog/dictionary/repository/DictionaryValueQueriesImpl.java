package com.pawelec97.catalog.dictionary.repository;

import com.pawelec97.catalog.common.SqlLike;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** Implementacja {@link DictionaryValueQueries}; Spring Data dołącza ją do {@link DictionaryValueRepository} po nazwie. */
class DictionaryValueQueriesImpl implements DictionaryValueQueries {

    private final NamedParameterJdbcTemplate jdbc;

    DictionaryValueQueriesImpl(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Dopasowanie po postaci znormalizowanej — ta sama reguła co unikalność słownika (FR-009, research R9).
     * Znaki specjalne LIKE we frazie dosłownie.
     */
    @Override
    public List<DictionaryValueOption> suggest(long dictionaryId, String normalizedPhrase, int limit) {
        return jdbc.query("""
                SELECT id, value FROM dictionary_value
                WHERE dictionary_id = :dictionaryId AND normalized_value LIKE :contains ESCAPE '\\'
                ORDER BY (normalized_value LIKE :prefix ESCAPE '\\') DESC, normalized_value, id
                LIMIT :limit
                """, new MapSqlParameterSource()
                        .addValue("dictionaryId", dictionaryId)
                        .addValue("contains", SqlLike.contains(normalizedPhrase))
                        .addValue("prefix", SqlLike.startsWith(normalizedPhrase))
                        .addValue("limit", limit),
                (rs, i) -> new DictionaryValueOption(rs.getLong("id"), rs.getString("value")));
    }

    @Override
    public Optional<DictionaryValueOption> findInDictionary(long dictionaryId, long valueId) {
        return jdbc.query("SELECT id, value FROM dictionary_value WHERE id = :valueId AND dictionary_id = :dictionaryId",
                        new MapSqlParameterSource().addValue("valueId", valueId).addValue("dictionaryId", dictionaryId),
                        (rs, i) -> new DictionaryValueOption(rs.getLong("id"), rs.getString("value")))
                .stream().findFirst();
    }

    /**
     * {@code ON CONFLICT DO NOTHING} na UNIQUE (dictionary_id, normalized_value): przy dwóch równoczesnych
     * dodaniach drugi INSERT czeka na pierwszy i nic nie wstawia. Id z {@code nextval}: wartości słownika powstają
     * tylko tu i w generatorze (nie przez JPA), więc nie kolidują z pulą id rezerwowaną przez Hibernate.
     */
    @Override
    public Optional<Long> insertIfAbsent(long dictionaryId, String value, String normalizedValue) {
        return jdbc.queryForList("""
                INSERT INTO dictionary_value (id, dictionary_id, value, normalized_value)
                VALUES (nextval('dictionary_value_seq'), :dictionaryId, :value, :normalized)
                ON CONFLICT (dictionary_id, normalized_value) DO NOTHING
                RETURNING id
                """, new MapSqlParameterSource()
                .addValue("dictionaryId", dictionaryId)
                .addValue("value", value)
                .addValue("normalized", normalizedValue), Long.class).stream().findFirst();
    }

    @Override
    public DictionaryValueOption getByNormalizedValue(long dictionaryId, String normalizedValue) {
        return jdbc.queryForObject("""
                SELECT id, value FROM dictionary_value WHERE dictionary_id = :dictionaryId AND normalized_value = :normalized
                """, new MapSqlParameterSource()
                        .addValue("dictionaryId", dictionaryId)
                        .addValue("normalized", normalizedValue),
                (rs, i) -> new DictionaryValueOption(rs.getLong("id"), rs.getString("value")));
    }
}
