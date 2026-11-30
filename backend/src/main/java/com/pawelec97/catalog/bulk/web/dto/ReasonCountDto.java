package com.pawelec97.catalog.bulk.web.dto;

import com.pawelec97.catalog.bulk.domain.BulkItemResult;
import java.util.List;

public record ReasonCountDto(BulkItemResult result, String reason, int count, List<ReasonExampleDto> examples) {
}
