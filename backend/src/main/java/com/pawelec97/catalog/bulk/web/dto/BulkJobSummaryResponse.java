package com.pawelec97.catalog.bulk.web.dto;

import com.pawelec97.catalog.bulk.domain.BulkJobStatus;
import java.time.Instant;

/** Pozycja menu „Ostatnie operacje”. */
public record BulkJobSummaryResponse(long id, BulkJobStatus status, String attributeName, int total, int processed,
                                     Instant createdAt) {
}
