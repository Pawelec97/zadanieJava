package com.pawelec97.catalog.bulk.repository;

import com.pawelec97.catalog.bulk.domain.BulkItemResult;
import java.util.List;

/** Ile produktów ma dany wynik z danego powodu i kilka z nich jako przykład. */
public record ReasonCount(BulkItemResult result, String reason, int count, List<ReasonExample> examples) {
}
