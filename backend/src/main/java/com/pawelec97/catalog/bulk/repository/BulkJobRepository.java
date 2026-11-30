package com.pawelec97.catalog.bulk.repository;

import com.pawelec97.catalog.bulk.domain.BulkChange;
import com.pawelec97.catalog.bulk.domain.BulkItemOutcome;
import com.pawelec97.catalog.product.repository.ProductListCriteria;
import java.util.List;
import java.util.Optional;

/**
 * Operacje zmiany masowej ({@code bulk_job}) i ich produkty ({@code bulk_job_item}): przyjęcie, przetwarzanie
 * w tle i raport.
 */
public interface BulkJobRepository {

    // ---- Przyjęcie ----

    /** Nowa operacja {@code PENDING}; {@code filter == null} — produkty wybrane ręcznie. */
    long insert(BulkChange change, String filter);

    /** Ręcznie wybrane produkty: nieistniejące id pomija, powtórzenia liczy raz. Zwraca liczbę produktów. */
    int insertItems(long jobId, List<Long> productIds);

    /** Wszystkie produkty spełniające kryteria listy, jednym {@code INSERT … SELECT}. Zwraca liczbę produktów. */
    int insertItems(long jobId, ProductListCriteria criteria);

    void updateTotal(long jobId, int total);

    // ---- Przetwarzanie ----

    /** Podejmuje najstarszą oczekującą operację ({@code RUNNING}); pusto, gdy nie ma żadnej. */
    Optional<Long> claimNextPending();

    /** Operacje {@code RUNNING} z poprzedniego uruchomienia → {@code INTERRUPTED}. Zwraca ich liczbę. */
    int interruptRunning();

    BulkChange findChange(long jobId);

    /** Kolejne nieprzetworzone produkty operacji. */
    List<Long> findUnprocessed(long jobId, int limit);

    /** Wyniki partii i liczniki operacji w jednej transakcji — postęp widoczny w trakcie. */
    void saveOutcomes(long jobId, List<BulkItemOutcome> outcomes);

    void markDone(long jobId);

    // ---- Raport ----

    Optional<BulkJobReport> findReport(long jobId, int examplesPerReason);

    List<BulkJobSummary> findRecent(int limit);
}
