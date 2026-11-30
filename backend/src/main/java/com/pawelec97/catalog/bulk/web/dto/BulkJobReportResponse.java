package com.pawelec97.catalog.bulk.web.dto;

import com.pawelec97.catalog.bulk.domain.BulkJobStatus;
import com.pawelec97.catalog.bulk.domain.BulkSelection;
import com.pawelec97.catalog.product.web.dto.AttributeValueDto;
import java.time.Instant;
import java.util.List;

/** {@code GET /api/bulk-jobs/{id}} — status, postęp i raport; {@code value == null} przy {@code clear}. */
public record BulkJobReportResponse(long id, BulkJobStatus status, long attributeId, String attributeName,
                                    AttributeValueDto value, boolean clear, BulkSelection selection, String filter,
                                    int total, int processed, int changed, int skipped, int failed,
                                    Instant createdAt, Instant startedAt, Instant finishedAt,
                                    List<ReasonCountDto> reasons) {
}
