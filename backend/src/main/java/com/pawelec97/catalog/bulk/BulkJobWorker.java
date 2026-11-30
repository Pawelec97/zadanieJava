package com.pawelec97.catalog.bulk;

import com.pawelec97.catalog.bulk.BulkProductUpdater.Change;
import com.pawelec97.catalog.bulk.BulkProductUpdater.Outcome;
import com.pawelec97.catalog.bulk.BulkProductUpdater.Result;
import com.pawelec97.catalog.product.domain.AttributeValue;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Wykonanie zmian masowych w tle (research R3, R4; decyzja 8b): poller podejmuje najstarszą oczekującą operację
 * i przetwarza jej snapshot partiami. Jeden wątek schedulera → operacje po kolei (FR-017); {@code SKIP LOCKED}
 * sprawia, że druga instancja nie podejmie tej samej operacji (wiele instancji — poza zakresem, README).
 * Każdy produkt we własnej transakcji ({@link BulkProductUpdater}); wyniki partii i liczniki — jedna krótka
 * transakcja na partię, więc postęp jest widoczny w trakcie, a nic nie trzyma długich blokad (FR-019).
 */
@Component
public class BulkJobWorker {

    private static final Logger log = LoggerFactory.getLogger(BulkJobWorker.class);

    static final int BATCH_SIZE = 500;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final BulkProductUpdater updater;
    private final boolean pollerEnabled;
    private volatile boolean recovered;
    private volatile boolean stopping;

    BulkJobWorker(JdbcTemplate jdbc, TransactionTemplate transaction, BulkProductUpdater updater,
                  @Value("${catalog.bulk.poller-enabled}") boolean pollerEnabled) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.updater = updater;
        this.pollerEnabled = pollerEnabled;
    }

    @Scheduled(fixedDelay = 1000)
    void poll() {
        if (!pollerEnabled) {
            return;
        }
        if (!recovered) {
            // Przed pierwszym podjęciem: to, co było w toku przed restartem, już nie jest przetwarzane (FR-018).
            interruptRunning();
            recovered = true;
        }
        while (runOnce()) {
            // kolejne oczekujące operacje od razu, bez czekania na następny takt
        }
    }

    /** Operacje {@code RUNNING} z poprzedniego uruchomienia → {@code INTERRUPTED}; wyniki zostają. */
    public int interruptRunning() {
        int interrupted = jdbc.update(
                "UPDATE bulk_job SET status = 'INTERRUPTED', finished_at = now() WHERE status = 'RUNNING'");
        if (interrupted > 0) {
            log.warn("Marked {} bulk job(s) interrupted by restart", interrupted);
        }
        return interrupted;
    }

    /**
     * Zamykanie aplikacji (zdarzenie przed niszczeniem beanów): bieżący produkt się kończy, wyniki zrobionej części
     * partii są zapisywane, a operacja zostaje {@code RUNNING} → po starcie {@code INTERRUPTED}. Bez tego produkty
     * z przerwanej partii byłyby zmienione, a w raporcie nieprzetworzone (FR-018). Scheduler czeka na to przy
     * zamknięciu ({@code spring.task.scheduling.shutdown.await-termination}).
     */
    @EventListener(ContextClosedEvent.class)
    public void stop() {
        stopping = true;
    }

    /** Podejmuje i wykonuje do końca najstarszą oczekującą operację; {@code false}, gdy nie ma żadnej. */
    public boolean runOnce() {
        if (stopping) {
            return false;
        }
        List<Long> claimed = jdbc.queryForList("""
                UPDATE bulk_job SET status = 'RUNNING', started_at = now()
                WHERE id = (SELECT id FROM bulk_job WHERE status = 'PENDING' ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING id
                """, Long.class);
        if (claimed.isEmpty()) {
            return false;
        }
        long jobId = claimed.getFirst();
        Change change = changeOf(jobId);
        log.info("Bulk job {} started", jobId);

        List<Long> batch;
        while (!(batch = nextBatch(jobId)).isEmpty()) {
            List<Outcome> outcomes = new ArrayList<>(batch.size());
            for (long productId : batch) {
                if (stopping) {
                    saveOutcomes(jobId, outcomes);
                    log.warn("Bulk job {} stopped by shutdown", jobId);
                    return false;
                }
                outcomes.add(updater.apply(productId, change));
            }
            saveOutcomes(jobId, outcomes);
        }

        jdbc.update("UPDATE bulk_job SET status = 'DONE', finished_at = now() WHERE id = ?", jobId);
        log.info("Bulk job {} done", jobId);
        return true;
    }

    private Change changeOf(long jobId) {
        return jdbc.queryForObject("""
                SELECT attribute_id, clear_value, value_text, value_num, value_bool, dict_value_id
                FROM bulk_job WHERE id = ?
                """, (rs, i) -> new Change(rs.getLong("attribute_id"), rs.getBoolean("clear_value")
                ? null
                : new AttributeValue(rs.getString("value_text"), rs.getBigDecimal("value_num"),
                        (Boolean) rs.getObject("value_bool"), rs.getObject("dict_value_id", Long.class))), jobId);
    }

    /** Bez ORDER BY: kolejność przetwarzania nie ma znaczenia, a indeks (job_id, result, …) od razu daje partię. */
    private List<Long> nextBatch(long jobId) {
        return jdbc.queryForList(
                "SELECT product_id FROM bulk_job_item WHERE job_id = ? AND result IS NULL LIMIT ?",
                Long.class, jobId, BATCH_SIZE);
    }

    private void saveOutcomes(long jobId, List<Outcome> outcomes) {
        transaction.executeWithoutResult(status -> {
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
                    """, outcomes.size(), count(outcomes, Result.CHANGED), count(outcomes, Result.SKIPPED),
                    count(outcomes, Result.FAILED), jobId);
        });
    }

    private static int count(List<Outcome> outcomes, Result result) {
        return (int) outcomes.stream().filter(o -> o.result() == result).count();
    }
}
