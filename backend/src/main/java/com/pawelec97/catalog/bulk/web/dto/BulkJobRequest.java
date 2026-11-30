package com.pawelec97.catalog.bulk.web.dto;

import com.pawelec97.catalog.product.web.dto.AttributeValueDto;

/** {@code POST /api/bulk-jobs}: ustaw {@code value} albo wyczyść ({@code clear: true}) atrybut w wybranych produktach. */
public record BulkJobRequest(Long attributeId, AttributeValueDto value, Boolean clear, SelectionDto selection) {
}
