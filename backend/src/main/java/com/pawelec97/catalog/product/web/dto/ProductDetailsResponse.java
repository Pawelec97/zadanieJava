package com.pawelec97.catalog.product.web.dto;

import com.pawelec97.catalog.product.domain.ProductStatus;
import java.time.Instant;
import java.util.List;

/** {@code GET /api/products/{id}} — produkt do formularza; {@code version} wraca w {@code PUT}. */
public record ProductDetailsResponse(long id, String ean, String name, ProductStatus status, long version,
                                     long categoryId, String categoryPath, int requiredFilled, int requiredTotal,
                                     Instant modifiedAt, List<ProductAttributeValuesDto> attributes) {
}
