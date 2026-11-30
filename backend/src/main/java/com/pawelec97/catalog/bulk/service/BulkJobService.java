package com.pawelec97.catalog.bulk.service;

import com.pawelec97.catalog.bulk.repository.BulkJobReport;
import com.pawelec97.catalog.bulk.repository.BulkJobSummary;
import java.util.List;
import java.util.Optional;

/** Zmiana masowa: przyjęcie zlecenia i odczyt raportu. Przetwarzanie w tle robi {@link BulkJobWorker}. */
public interface BulkJobService {

    /**
     * Sprawdza zlecenie i zapisuje listę produktów, których dotyczy; nie zmienia jeszcze żadnego produktu.
     *
     * @throws com.pawelec97.catalog.common.ValidationException błędy przy polach zlecenia
     */
    BulkJobAccepted create(BulkJobCommand command);

    Optional<BulkJobReport> findReport(long id);

    List<BulkJobSummary> findRecent(int limit);
}
