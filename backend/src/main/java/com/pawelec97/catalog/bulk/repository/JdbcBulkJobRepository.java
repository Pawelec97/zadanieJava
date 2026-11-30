package com.pawelec97.catalog.bulk.repository;

import com.pawelec97.catalog.bulk.domain.BulkChange;
import com.pawelec97.catalog.bulk.domain.BulkItemOutcome;
import com.pawelec97.catalog.bulk.domain.BulkItemResult;
import com.pawelec97.catalog.bulk.domain.BulkJobStatus;
import com.pawelec97.catalog.bulk.domain.BulkSelection;
import com.pawelec97.catalog.product.domain.AttributeValue;
import com.pawelec97.catalog.product.repository.LabeledAttributeValue;
import com.pawelec97.catalog.product.repository.ProductFilterSql;
import com.pawelec97.catalog.product.repository.ProductListCriteria;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcBulkJobRepository implements BulkJobRepository {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final ProductFilterSql filterSql;

    public JdbcBulkJobRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate named, ProductFilterSql filterSql) {
        this.jdbc = jdbc;
        this.named = named;
        this.filterSql = filterSql;
    }

    // ---- Przyjęcie ----

    @Override
    public long insert(BulkChange change, String filter) {
        long jobId = jdbc.queryForObject("SELECT nextval('bulk_job_seq')", Long.class);
        AttributeValue value = change.value();
        named.update("""
                INSERT INTO bulk_job (id, status, attribute_id, clear_value, value_text, value_num, value_bool,
                                      dict_value_id, selection, filter_query, total, created_at)
                VALUES (:id, 'PENDING', :attributeId, :clear, :text, :number, :bool, :dictValueId,
                        :selection, :filter, 0, now())
                """, new MapSqlParameterSource()
                .addValue("id", jobId)
                .addValue("attributeId", change.attributeId())
                .addValue("clear", change.clear())
                .addValue("text", value == null ? null : value.text())
                .addValue("number", value == null ? null : value.number())
                .addValue("bool", value == null ? null : value.bool())
                .addValue("dictValueId", value == null ? null : value.dictValueId())
                .addValue("selection", (filter == null ? BulkSelection.MANUAL : BulkSelection.FILTER).name())
                .addValue("filter", filter));
        return jobId;
    }

    @Override
    public int insertItems(long jobId, List<Long> productIds) {
        Long[] ids = productIds.toArray(Long[]::new);
        return jdbc.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO bulk_job_item (job_id, product_id) SELECT ?, p.id FROM product p WHERE p.id = ANY (?)");
            statement.setLong(1, jobId);
            statement.setArray(2, connection.createArrayOf("bigint", ids));
            return statement;
        });
    }

    /** Ten sam WHERE co lista (research R2) — bez przesyłania dziesiątek tysięcy id. */
    @Override
    public int insertItems(long jobId, ProductListCriteria criteria) {
        MapSqlParameterSource params = new MapSqlParameterSource("jobId", jobId);
        String where = filterSql.where(criteria, params);
        return named.update("INSERT INTO bulk_job_item (job_id, product_id) SELECT :jobId, p.id FROM product p" + where,
                params);
    }

    @Override
    public void updateTotal(long jobId, int total) {
        jdbc.update("UPDATE bulk_job SET total = ? WHERE id = ?", total, jobId);
    }

    // ---- Przetwarzanie ----

    /** {@code SKIP LOCKED}: druga instancja aplikacji nie podejmie tej samej operacji. */
    @Override
    public Optional<Long> claimNextPending() {
        return jdbc.queryForList("""
                UPDATE bulk_job SET status = 'RUNNING', started_at = now()
                WHERE id = (SELECT id FROM bulk_job WHERE status = 'PENDING' ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING id
                """, Long.class).stream().findFirst();
    }

    @Override
    public int interruptRunning() {
        return jdbc.update("UPDATE bulk_job SET status = 'INTERRUPTED', finished_at = now() WHERE status = 'RUNNING'");
    }

    @Override
    public BulkChange findChange(long jobId) {
        return jdbc.queryForObject("""
                SELECT attribute_id, clear_value, value_text, value_num, value_bool, dict_value_id
                FROM bulk_job WHERE id = ?
                """, (rs, i) -> new BulkChange(rs.getLong("attribute_id"), rs.getBoolean("clear_value")
                ? null
                : new AttributeValue(rs.getString("value_text"), rs.getBigDecimal("value_num"),
                        (Boolean) rs.getObject("value_bool"), rs.getObject("dict_value_id", Long.class))), jobId);
    }

    /** Bez ORDER BY: kolejność przetwarzania nie ma znaczenia, a indeks (job_id, result, …) od razu daje partię. */
    @Override
    public List<Long> findUnprocessed(long jobId, int limit) {
        return jdbc.queryForList(
                "SELECT product_id FROM bulk_job_item WHERE job_id = ? AND result IS NULL LIMIT ?",
                Long.class, jobId, limit);
    }

    @Override
    @Transactional
    public void saveOutcomes(long jobId, List<BulkItemOutcome> outcomes) {
        jdbc.batchUpdate("UPDATE bulk_job_item SET result = ?, reason = ? WHERE job_id = ? AND product_id = ?",
                outcomes, outcomes.size(), (ps, outcome) -> {
                    ps.setString(1, outcome.result().name());
                    ps.setString(2, outcome.reason());
                    ps.setLong(3, jobId);
                    ps.setLong(4, outcome.productId());
                });
        jdbc.update("""
                UPDATE bulk_job
                SET processed = processed + ?, changed = changed + ?, skipped = skipped + ?, failed = failed + ?
                WHERE id = ?
                """, outcomes.size(), count(outcomes, BulkItemResult.CHANGED), count(outcomes, BulkItemResult.SKIPPED),
                count(outcomes, BulkItemResult.FAILED), jobId);
    }

    @Override
    public void markDone(long jobId) {
        jdbc.update("UPDATE bulk_job SET status = 'DONE', finished_at = now() WHERE id = ?", jobId);
    }

    // ---- Raport ----

    /** Liczniki z {@code bulk_job}; powody i przykłady jednym zapytaniem z {@code bulk_job_item} (FR-015). */
    @Override
    public Optional<BulkJobReport> findReport(long jobId, int examplesPerReason) {
        List<BulkJobReport> jobs = jdbc.query("""
                SELECT j.*, a.name AS attribute_name, dv.value AS dict_label
                FROM bulk_job j
                JOIN attribute a ON a.id = j.attribute_id
                LEFT JOIN dictionary_value dv ON dv.id = j.dict_value_id
                WHERE j.id = ?
                """, (rs, i) -> {
            boolean clear = rs.getBoolean("clear_value");
            LabeledAttributeValue value = clear ? null : new LabeledAttributeValue(rs.getString("value_text"),
                    rs.getBigDecimal("value_num"), (Boolean) rs.getObject("value_bool"),
                    rs.getObject("dict_value_id", Long.class), rs.getString("dict_label"));
            return new BulkJobReport(rs.getLong("id"), BulkJobStatus.valueOf(rs.getString("status")),
                    rs.getLong("attribute_id"), rs.getString("attribute_name"), value, clear,
                    BulkSelection.valueOf(rs.getString("selection")), rs.getString("filter_query"),
                    rs.getInt("total"), rs.getInt("processed"), rs.getInt("changed"), rs.getInt("skipped"),
                    rs.getInt("failed"), instant(rs.getTimestamp("created_at")),
                    instant(rs.getTimestamp("started_at")), instant(rs.getTimestamp("finished_at")), List.of());
        }, jobId);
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
            BulkItemResult result = BulkItemResult.valueOf(rs.getString("result"));
            String reason = rs.getString("reason");
            int count = rs.getInt("total");
            reasons.computeIfAbsent(result + "/" + reason, k -> new ReasonCount(result, reason, count, new ArrayList<>()))
                    .examples().add(new ReasonExample(rs.getLong("product_id"), rs.getString("name")));
        }, jobId, examplesPerReason);
        return Optional.of(jobs.getFirst().withReasons(List.copyOf(reasons.values())));
    }

    @Override
    public List<BulkJobSummary> findRecent(int limit) {
        return jdbc.query("""
                SELECT j.id, j.status, a.name AS attribute_name, j.total, j.processed, j.created_at
                FROM bulk_job j JOIN attribute a ON a.id = j.attribute_id
                ORDER BY j.id DESC LIMIT ?
                """, (rs, i) -> new BulkJobSummary(rs.getLong("id"), BulkJobStatus.valueOf(rs.getString("status")),
                rs.getString("attribute_name"), rs.getInt("total"), rs.getInt("processed"),
                instant(rs.getTimestamp("created_at"))), limit);
    }

    private static int count(List<BulkItemOutcome> outcomes, BulkItemResult result) {
        return (int) outcomes.stream().filter(o -> o.result() == result).count();
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
