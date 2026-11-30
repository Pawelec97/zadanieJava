package com.pawelec97.catalog.bulk.repository;

import com.pawelec97.catalog.bulk.domain.BulkJobStatus;
import java.time.Instant;

/** Operacja na liście „Ostatnie operacje”. */
public record BulkJobSummary(long id, BulkJobStatus status, String attributeName, int total, int processed,
                             Instant createdAt) {
}
