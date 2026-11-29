package com.pawelec97.catalog.attribute;

import com.pawelec97.catalog.dictionary.DictionaryNormalizer;
import com.pawelec97.catalog.dictionary.DictionaryService;
import com.pawelec97.catalog.dictionary.DictionaryService.DictionaryValueRef;
import com.pawelec97.catalog.product.ListParametersException;
import com.pawelec97.catalog.product.ProductListQuery;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Atrybuty słownikowe: podpowiedzi wartości (filtr listy 002, pola formularza 003) i dodawanie brakującej
 * wartości z formularza (003, contracts/api.md).
 */
@RestController
public class AttributeController {

    static final int MIN_QUERY = 2;
    static final int MAX_LIMIT = 20;
    static final int MAX_VALUE_LENGTH = 255;

    private final NamedParameterJdbcTemplate jdbc;
    private final DictionaryService dictionaries;

    public AttributeController(NamedParameterJdbcTemplate jdbc, DictionaryService dictionaries) {
        this.jdbc = jdbc;
        this.dictionaries = dictionaries;
    }

    /**
     * {@code GET /api/attributes?type=DICTIONARY} — atrybuty do wyboru w filtrze (002); bez {@code type} — wszystkie,
     * do wyboru w zmianie masowej (004). Kilkaset wierszy — jedna lista bez stronicowania.
     */
    @GetMapping("/api/attributes")
    List<AttributeOption> attributes(@RequestParam(required = false) AttributeType type) {
        return jdbc.query("""
                SELECT id, code, name, type, multi_value, dictionary_id FROM attribute
                WHERE CAST(:type AS varchar) IS NULL OR type = :type
                ORDER BY name, id
                """, new MapSqlParameterSource("type", type == null ? null : type.name()),
                (rs, i) -> new AttributeOption(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                        AttributeType.valueOf(rs.getString("type")), rs.getBoolean("multi_value"),
                        rs.getObject("dictionary_id", Long.class)));
    }

    /**
     * {@code GET /api/attributes/{id}/values?q=&limit=} — podpowiedzi z dużego słownika (FR-009, research R9):
     * dopasowanie po postaci znormalizowanej (ta sama reguła co unikalność słownika), najpierw wartości
     * zaczynające się od frazy, maks. 20.
     */
    @GetMapping("/api/attributes/{id}/values")
    List<ValueOption> values(@PathVariable long id, @RequestParam String q,
                             @RequestParam(defaultValue = "20") int limit) {
        long dictionaryId = dictionaryOf(id);
        String normalized = DictionaryNormalizer.normalize(q);
        if (normalized.codePointCount(0, normalized.length()) < MIN_QUERY) {
            throw new ListParametersException(Map.of("q", "MIN_LENGTH_2"));
        }
        String escaped = ProductListQuery.escapeLike(normalized);
        return jdbc.query("""
                SELECT id, value FROM dictionary_value
                WHERE dictionary_id = :dictionaryId AND normalized_value LIKE :contains ESCAPE '\\'
                ORDER BY (normalized_value LIKE :prefix ESCAPE '\\') DESC, normalized_value, id
                LIMIT :limit
                """, new MapSqlParameterSource()
                        .addValue("dictionaryId", dictionaryId)
                        .addValue("contains", "%" + escaped + "%")
                        .addValue("prefix", escaped + "%")
                        .addValue("limit", Math.clamp(limit, 1, MAX_LIMIT)),
                (rs, i) -> new ValueOption(rs.getLong("id"), rs.getString("value")));
    }

    /** {@code GET /api/attributes/{id}/values/{valueId}} — etykieta wartości z linku; 404, gdy spoza słownika atrybutu. */
    @GetMapping("/api/attributes/{id}/values/{valueId}")
    ValueOption value(@PathVariable long id, @PathVariable long valueId) {
        long dictionaryId = dictionaryOf(id);
        return jdbc.query("SELECT id, value FROM dictionary_value WHERE id = :valueId AND dictionary_id = :dictionaryId",
                        new MapSqlParameterSource().addValue("valueId", valueId).addValue("dictionaryId", dictionaryId),
                        (rs, i) -> new ValueOption(rs.getLong("id"), rs.getString("value")))
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Value not in attribute dictionary"));
    }

    /**
     * {@code POST /api/attributes/{id}/values} — dodanie brakującej wartości z formularza (003, FR-016/017).
     * Od razu do słownika (Clarifications Q2), przez {@link DictionaryService#addValue}: wartość równa istniejącej
     * po normalizacji zwraca istniejącą pozycję ({@code 200}), nowa — {@code 201}.
     */
    @PostMapping("/api/attributes/{id}/values")
    ResponseEntity<AddedValue> addValue(@PathVariable long id, @RequestBody NewValue request) {
        long dictionaryId = dictionaryOf(id);
        String value = request == null ? null : request.value();
        if (value == null || value.isBlank()) {
            throw new ListParametersException(Map.of("value", "REQUIRED"));
        }
        if (value.strip().length() > MAX_VALUE_LENGTH) {
            throw new ListParametersException(Map.of("value", "TOO_LONG"));
        }
        DictionaryValueRef ref = dictionaries.addValue(dictionaryId, value);
        AddedValue body = new AddedValue(ref.id(), ref.value(), ref.created());
        return ResponseEntity.status(ref.created() ? HttpStatus.CREATED : HttpStatus.OK).body(body);
    }

    private long dictionaryOf(long attributeId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT type, dictionary_id FROM attribute WHERE id = :id", new MapSqlParameterSource("id", attributeId));
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attribute not found");
        }
        Object dictionaryId = rows.getFirst().get("dictionary_id");
        if (dictionaryId == null) {
            throw new ListParametersException(Map.of("attributeId", "NOT_DICTIONARY_ATTRIBUTE"));
        }
        return ((Number) dictionaryId).longValue();
    }

    record AttributeOption(long id, String code, String name, AttributeType type, boolean multiValue,
                           Long dictionaryId) {
    }

    record ValueOption(long id, String value) {
    }

    record NewValue(String value) {
    }

    record AddedValue(long id, String value, boolean created) {
    }
}
