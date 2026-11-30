package com.pawelec97.catalog.bulk.service;

import com.pawelec97.catalog.bulk.domain.BulkChange;
import com.pawelec97.catalog.bulk.domain.BulkItemOutcome;
import com.pawelec97.catalog.bulk.repository.BulkJobRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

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

    private final BulkJobRepository jobs;
    private final BulkProductUpdater updater;
    private final boolean pollerEnabled;
    private volatile boolean recovered;
    private volatile boolean stopping;

    BulkJobWorker(BulkJobRepository jobs, BulkProductUpdater updater,
                  @Value("${catalog.bulk.poller-enabled}") boolean pollerEnabled) {
        this.jobs = jobs;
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
        int interrupted = jobs.interruptRunning();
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
        Optional<Long> claimed = jobs.claimNextPending();
        if (claimed.isEmpty()) {
            return false;
        }
        long jobId = claimed.get();
        BulkChange change = jobs.findChange(jobId);
        log.info("Bulk job {} started", jobId);

        List<Long> batch;
        while (!(batch = jobs.findUnprocessed(jobId, BATCH_SIZE)).isEmpty()) {
            List<BulkItemOutcome> outcomes = new ArrayList<>(batch.size());
            for (long productId : batch) {
                if (stopping) {
                    jobs.saveOutcomes(jobId, outcomes);
                    log.warn("Bulk job {} stopped by shutdown", jobId);
                    return false;
                }
                outcomes.add(updater.apply(productId, change));
            }
            jobs.saveOutcomes(jobId, outcomes);
        }

        jobs.markDone(jobId);
        log.info("Bulk job {} done", jobId);
        return true;
    }
}
