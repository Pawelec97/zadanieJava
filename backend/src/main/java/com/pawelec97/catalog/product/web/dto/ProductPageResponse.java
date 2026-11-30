package com.pawelec97.catalog.product.web.dto;

import java.util.List;

/** {@code GET /api/products} — strona listy; {@code total} to liczba wszystkich produktów spełniających filtry. */
public record ProductPageResponse(List<ProductListItemResponse> items, int page, int size, long total) {
}
