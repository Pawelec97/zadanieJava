package com.pawelec97.catalog.bulk.repository;

import com.pawelec97.catalog.bulk.domain.BulkJobStatus;
import com.pawelec97.catalog.bulk.domain.BulkSelection;
import com.pawelec97.catalog.product.repository.LabeledAttributeValue;
import java.time.Instant;
import java.util.List;

/**
 * Status operacji z licznikami i raportem: pominięte i nieudane pogrupowane według powodu, z kilkoma przykładami.
 * {@code value == null} przy {@code clear}.
 */
public record BulkJobReport(long id, BulkJobStatus status, long attributeId, String attributeName,
                            LabeledAttributeValue value, boolean clear, BulkSelection selection, String filter,
                            int total, int processed, int changed, int skipped, int failed,
                            Instant createdAt, Instant startedAt, Instant finishedAt, List<ReasonCount> reasons) {

    BulkJobReport withReasons(List<ReasonCount> list) {
        return new BulkJobReport(id, status, attributeId, attributeName, value, clear, selection, filter, total,
                processed, changed, skipped, failed, createdAt, startedAt, finishedAt, list);
    }
}
