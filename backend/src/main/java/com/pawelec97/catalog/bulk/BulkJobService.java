package com.pawelec97.catalog.bulk;

import com.pawelec97.catalog.attribute.AttributeType;
import com.pawelec97.catalog.category.EffectiveAttributesQuery.EffectiveAttributeDefinition;
import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.product.domain.AttributeValue;
import com.pawelec97.catalog.product.domain.AttributeValueRules;
import com.pawelec97.catalog.product.repository.ProductFilterSql;
import com.pawelec97.catalog.product.repository.ProductListCriteria;
import com.pawelec97.catalog.product.service.ProductValidator;
import com.pawelec97.catalog.product.web.dto.AttributeValueDto;
import com.pawelec97.catalog.product.web.mapper.AttributeValueMapper;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Przyjęcie zmiany masowej i odczyt raportu (research R1, R2, R5, R6). Przyjęcie tylko zapisuje definicję
 * i snapshot zbioru — przetwarzanie robi {@link BulkJobWorker} w tle, więc odpowiedź wraca od razu (FR-005).
 */
@Service
public class BulkJobService {

    static final int FILTER_MAX = 2000;
    static final int EXAMPLES_PER_REASON = 5;

    /** Parametry stronicowania i sortowania listy nie zmieniają zbioru — pomijamy je w filtrze operacji. */
    private static final Set<String> NOT_FILTERS = Set.of("page", "size", "sort", "dir");

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final ProductFilterSql filterSql;
    private final AttributeValueMapper values;

    public BulkJobService(JdbcTemplate jdbc, NamedParameterJdbcTemplate named, ProductFilterSql filterSql,
                          AttributeValueMapper values) {
        this.jdbc = jdbc;
        this.named = named;
        this.filterSql = filterSql;
        this.values = values;
    }

    public record BulkJobRequest(Long attributeId, AttributeValueDto value, Boolean clear, Selection selection) {
    }

    /** Dokładnie jedno: ręcznie wybrane id albo kryteria listy jako query string (jak w adresie listy 002). */
    public record Selection(List<Long> productIds, String filter) {
    }

    public record BulkJobAccepted(long id, String status, int total) {
    }

    /**
     * Definicja sprawdzana przed startem (FR-004) — błędy przy polach, nie dla każdego produktu osobno.
     * Job i snapshot w jednej transakcji: zbiór ustalony w chwili przyjęcia (FR-006).
     */
    @Transactional
    public BulkJobAccepted create(BulkJobRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        EffectiveAttributeDefinition attribute = attribute(request.attributeId(), errors);
        boolean clear = Boolean.TRUE.equals(request.clear());
        AttributeValue value = clear || attribute == null ? null : value(attribute, request.value(), errors);
        ProductListCriteria criteria = selection(request.selection(), errors);
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }

        long jobId = jdbc.queryForObject("SELECT nextval('bulk_job_seq')", Long.class);
        boolean manual = criteria == null;
        named.update("""
                INSERT INTO bulk_job (id, status, attribute_id, clear_value, value_text, value_num, value_bool,
                                      dict_value_id, selection, filter_query, total, created_at)
                VALUES (:id, 'PENDING', :attributeId, :clear, :text, :number, :bool, :dictValueId,
                        :selection, :filter, 0, now())
                """, new MapSqlParameterSource()
                .addValue("id", jobId)
                .addValue("attributeId", attribute.attributeId())
                .addValue("clear", clear)
                .addValue("text", value == null ? null : value.text())
                .addValue("number", value == null ? null : value.number())
                .addValue("bool", value == null ? null : value.bool())
                .addValue("dictValueId", value == null ? null : value.dictValueId())
                .addValue("selection", manual ? "MANUAL" : "FILTER")
                .addValue("filter", manual ? null : request.selection().filter()));

        int total = manual ? snapshotOfIds(jobId, request.selection().productIds()) : snapshotOfFilter(jobId, criteria);
        if (total == 0) {
            // Rollback całej operacji — job bez produktów nie powstaje.
            throw ValidationException.of("selection", "EMPTY");
        }
        jdbc.update("UPDATE bulk_job SET total = ? WHERE id = ?", total, jobId);
        return new BulkJobAccepted(jobId, "PENDING", total);
    }

    /** Jedno zapytanie z tym samym WHERE co lista (research R2) — bez przesyłania dziesiątek tysięcy id. */
    private int snapshotOfFilter(long jobId, ProductListCriteria criteria) {
        MapSqlParameterSource params = new MapSqlParameterSource("jobId", jobId);
        String where = filterSql.where(criteria, params);
        return named.update("INSERT INTO bulk_job_item (job_id, product_id) SELECT :jobId, p.id FROM product p" + where,
                params);
    }

    /** Ręczny wybór: nieistniejące id pomijamy, powtórzenia liczą się raz. */
    private int snapshotOfIds(long jobId, List<Long> ids) {
        Long[] array = ids.toArray(Long[]::new);
        return jdbc.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO bulk_job_item (job_id, product_id) SELECT ?, p.id FROM product p WHERE p.id = ANY (?)");
            statement.setLong(1, jobId);
            statement.setArray(2, connection.createArrayOf("bigint", array));
            return statement;
        });
    }

    private EffectiveAttributeDefinition attribute(Long attributeId, Map<String, String> errors) {
        if (attributeId == null) {
            errors.put("attributeId", "REQUIRED");
            return null;
        }
        List<EffectiveAttributeDefinition> found = jdbc.query("""
                SELECT id, code, name, type, multi_value, dictionary_id FROM attribute WHERE id = ?
                """, (rs, i) -> new EffectiveAttributeDefinition(rs.getLong("id"), rs.getString("code"),
                rs.getString("name"), AttributeType.valueOf(rs.getString("type")), rs.getBoolean("multi_value"),
                rs.getObject("dictionary_id", Long.class), false), attributeId);
        if (found.isEmpty()) {
            errors.put("attributeId", "NOT_FOUND");
            return null;
        }
        return found.getFirst();
    }

    /** Ta sama reguła typu wartości co zapis produktu ({@link ProductValidator#checkValue}). */
    private AttributeValue value(EffectiveAttributeDefinition attribute, AttributeValueDto json, Map<String, String> errors) {
        AttributeValue value;
        try {
            value = json == null ? null : values.toDomain(json);
        } catch (NumberFormatException e) {
            errors.put("value", "WRONG_TYPE");
            return null;
        }
        // Pusta wartość to nie „ustaw”, tylko „wyczyść” — musi być wybrana jawnie.
        if (value == null || !AttributeValueRules.isFilled(List.of(value))) {
            errors.put("value", "REQUIRED");
            return null;
        }
        Map<Long, Long> dictionaryOfValue = value.dictValueId() == null ? Map.of() : jdbc.query(
                "SELECT dictionary_id FROM dictionary_value WHERE id = ?",
                (rs, i) -> rs.getLong("dictionary_id"), value.dictValueId()).stream()
                .findFirst().map(dictionaryId -> Map.of(value.dictValueId(), dictionaryId)).orElse(Map.of());
        String error = ProductValidator.checkValue(attribute, value, dictionaryOfValue);
        if (error != null) {
            errors.put("value", error);
            return null;
        }
        return value;
    }

    /** {@code null} dla ręcznego wyboru; kryteria listy dla filtra (błędy kryteriów jak w 002). */
    private ProductListCriteria selection(Selection selection, Map<String, String> errors) {
        if (selection == null || (selection.productIds() == null) == (selection.filter() == null)) {
            errors.put("selection", "REQUIRED");
            return null;
        }
        if (selection.productIds() != null) {
            if (selection.productIds().isEmpty()) {
                errors.put("selection", "EMPTY");
            }
            return null;
        }
        if (selection.filter().length() > FILTER_MAX) {
            errors.put("selection", "TOO_LONG");
            return null;
        }
        try {
            return ProductListCriteria.from(parseQuery(selection.filter()));
        } catch (ValidationException e) {
            errors.putAll(e.errors());
            return null;
        }
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> params = new LinkedHashMap<>();
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String val = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            if (!NOT_FILTERS.contains(key)) {
                params.put(key, val);
            }
        }
        return params;
    }

    // ---- Raport ----

    public record BulkJobReport(long id, String status, long attributeId, String attributeName, AttributeValueDto value,
                                boolean clear, String selection, String filter, int total, int processed,
                                int changed, int skipped, int failed, Instant createdAt, Instant startedAt,
                                Instant finishedAt, List<ReasonCount> reasons) {

        BulkJobReport withReasons(List<ReasonCount> list) {
            return new BulkJobReport(id, status, attributeId, attributeName, value, clear, selection, filter, total,
                    processed, changed, skipped, failed, createdAt, startedAt, finishedAt, list);
        }
    }

    public record ReasonCount(String result, String reason, int count, List<Example> examples) {
    }

    public record Example(long id, String name) {
    }

    public record BulkJobSummary(long id, String status, String attributeName, int total, int processed,
                                 Instant createdAt) {
    }

    /** Liczniki z {@code bulk_job}; powody i przykłady jednym zapytaniem z {@code bulk_job_item} (FR-015). */
    public Optional<BulkJobReport> report(long id) {
        List<BulkJobReport> jobs = jdbc.query("""
                SELECT j.*, a.name AS attribute_name, dv.value AS dict_label
                FROM bulk_job j
                JOIN attribute a ON a.id = j.attribute_id
                LEFT JOIN dictionary_value dv ON dv.id = j.dict_value_id
                WHERE j.id = ?
                """, (rs, i) -> {
            boolean clear = rs.getBoolean("clear_value");
            var number = rs.getBigDecimal("value_num");
            AttributeValueDto value = clear ? null : new AttributeValueDto(rs.getString("value_text"),
                    number == null ? null : number.stripTrailingZeros().toPlainString(),
                    (Boolean) rs.getObject("value_bool"), rs.getObject("dict_value_id", Long.class),
                    rs.getString("dict_label"));
            return new BulkJobReport(rs.getLong("id"), rs.getString("status"), rs.getLong("attribute_id"),
                    rs.getString("attribute_name"), value, clear, rs.getString("selection"),
                    rs.getString("filter_query"), rs.getInt("total"), rs.getInt("processed"), rs.getInt("changed"),
                    rs.getInt("skipped"), rs.getInt("failed"), instant(rs.getTimestamp("created_at")),
                    instant(rs.getTimestamp("started_at")), instant(rs.getTimestamp("finished_at")), List.of());
        }, id);
        if (jobs.isEmpty()) {
            return Optional.empty();
        }

        // Pominięte i nieudane: licznik per powód + kilka przykładów — bez listy wszystkich pozycji (pitfalls A.3).
        Map<String, ReasonCount> reasons = new LinkedHashMap<>();
        jdbc.query("""
                SELECT result, reason, total, product_id, name FROM (
                    SELECT i.result, i.reason, i.product_id, p.name,
                           count(*) OVER w AS total, row_number() OVER (w ORDER BY i.product_id) AS rn
                    FROM bulk_job_item i JOIN product p ON p.id = i.product_id
                    WHERE i.job_id = ? AND i.result IN ('SKIPPED', 'FAILED')
                    WINDOW w AS (PARTITION BY i.result, i.reason)
                ) x
                WHERE rn <= ?
                ORDER BY result DESC, total DESC, reason, rn
                """, rs -> {
            String result = rs.getString("result");
            String reason = rs.getString("reason");
            int count = rs.getInt("total");
            reasons.computeIfAbsent(result + "/" + reason, k -> new ReasonCount(result, reason, count, new ArrayList<>()))
                    .examples().add(new Example(rs.getLong("product_id"), rs.getString("name")));
        }, id, EXAMPLES_PER_REASON);
        return Optional.of(jobs.getFirst().withReasons(List.copyOf(reasons.values())));
    }

    public List<BulkJobSummary> recent(int limit) {
        return jdbc.query("""
                SELECT j.id, j.status, a.name AS attribute_name, j.total, j.processed, j.created_at
                FROM bulk_job j JOIN attribute a ON a.id = j.attribute_id
                ORDER BY j.id DESC LIMIT ?
                """, (rs, i) -> new BulkJobSummary(rs.getLong("id"), rs.getString("status"),
                rs.getString("attribute_name"), rs.getInt("total"), rs.getInt("processed"),
                instant(rs.getTimestamp("created_at"))), Math.clamp(limit, 1, 20));
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
