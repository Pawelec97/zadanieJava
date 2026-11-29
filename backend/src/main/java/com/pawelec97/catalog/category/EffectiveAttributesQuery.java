package com.pawelec97.catalog.category;

import com.pawelec97.catalog.attribute.AttributeType;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Atrybuty obowiązujące produkt w kategorii (FR-005): przypisania z kategorii i wszystkich
 * przodków — przodek to kategoria, której {@code path} jest prefiksem ścieżki — z wymaganiem
 * „wymagany gdziekolwiek na ścieżce” ({@code bool_or}). Jedno zapytanie, bez rekursji i N+1.
 */
@Component
public class EffectiveAttributesQuery {

    private static final String SQL = """
            SELECT a.id, a.code, a.type, a.multi_value, a.dictionary_id, bool_or(ca.required) AS required
            FROM category c
            JOIN category anc ON c.path LIKE anc.path || '%'
            JOIN category_attribute ca ON ca.category_id = anc.id
            JOIN attribute a ON a.id = ca.attribute_id
            WHERE c.id = ?
            GROUP BY a.id, a.code, a.type, a.multi_value, a.dictionary_id
            ORDER BY a.id
            """;

    private final JdbcTemplate jdbc;

    public EffectiveAttributesQuery(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<EffectiveAttributeDefinition> forCategory(long categoryId) {
        return jdbc.query(SQL, (rs, i) -> new EffectiveAttributeDefinition(
                rs.getLong("id"),
                rs.getString("code"),
                AttributeType.valueOf(rs.getString("type")),
                rs.getBoolean("multi_value"),
                rs.getObject("dictionary_id", Long.class),
                rs.getBoolean("required")), categoryId);
    }

    public record EffectiveAttributeDefinition(long attributeId, String code, AttributeType type,
                                               boolean multiValue, Long dictionaryId, boolean required) {
    }
}
