package com.pawelec97.catalog.category;

import com.pawelec97.catalog.attribute.AttributeType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Atrybuty obowiązujące produkt w kategorii (FR-005): przypisania z kategorii i wszystkich
 * przodków — przodek to kategoria, której {@code path} jest prefiksem ścieżki — z wymaganiem
 * „wymagany gdziekolwiek na ścieżce” ({@code bool_or}). Jedno zapytanie, bez rekursji i N+1.
 * Kolejność jak w formularzu (003): najpierw wymagane, potem opcjonalne, w grupach po nazwie.
 */
@Component
public class EffectiveAttributesQuery {

    private static final String SQL = """
            SELECT a.id, a.code, a.name, a.type, a.multi_value, a.dictionary_id, bool_or(ca.required) AS required
            FROM category c
            JOIN category anc ON c.path LIKE anc.path || '%'
            JOIN category_attribute ca ON ca.category_id = anc.id
            JOIN attribute a ON a.id = ca.attribute_id
            WHERE c.id = ?
            GROUP BY a.id, a.code, a.name, a.type, a.multi_value, a.dictionary_id
            ORDER BY bool_or(ca.required) DESC, a.name, a.id
            """;

    /**
     * Kategoria, w której atrybut przypisano najwyżej na ścieżce — „skąd pochodzi” pole formularza.
     * Zaostrzenie w potomku nie zmienia pochodzenia (atrybut nadal jest odziedziczony).
     */
    private static final String ORIGIN_SQL = """
            SELECT DISTINCT ON (ca.attribute_id) ca.attribute_id, anc.id, anc.name, length(anc.path) AS path_length
            FROM category c
            JOIN category anc ON c.path LIKE anc.path || '%'
            JOIN category_attribute ca ON ca.category_id = anc.id
            WHERE c.id = ?
            ORDER BY ca.attribute_id, length(anc.path)
            """;

    private final JdbcTemplate jdbc;

    public EffectiveAttributesQuery(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<EffectiveAttributeDefinition> forCategory(long categoryId) {
        return jdbc.query(SQL, (rs, i) -> new EffectiveAttributeDefinition(
                rs.getLong("id"),
                rs.getString("code"),
                rs.getString("name"),
                AttributeType.valueOf(rs.getString("type")),
                rs.getBoolean("multi_value"),
                rs.getObject("dictionary_id", Long.class),
                rs.getBoolean("required")), categoryId);
    }

    /** attributeId → kategoria pochodzenia; {@code level} rośnie od korzenia w dół ścieżki. */
    public Map<Long, AttributeOrigin> originsForCategory(long categoryId) {
        Map<Long, AttributeOrigin> origins = new HashMap<>();
        jdbc.query(ORIGIN_SQL, rs -> {
            origins.put(rs.getLong("attribute_id"),
                    new AttributeOrigin(rs.getLong("id"), rs.getString("name"), rs.getInt("path_length")));
        }, categoryId);
        return origins;
    }

    public record AttributeOrigin(long categoryId, String categoryName, int level) {
    }

    public record EffectiveAttributeDefinition(long attributeId, String code, String name, AttributeType type,
                                               boolean multiValue, Long dictionaryId, boolean required) {
    }
}
