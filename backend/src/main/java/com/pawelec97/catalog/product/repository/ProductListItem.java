package com.pawelec97.catalog.product.repository;

import com.pawelec97.catalog.product.domain.ProductStatus;
import java.time.Instant;

public record ProductListItem(long id, String name, String ean, String categoryPath, ProductStatus status,
                              int requiredFilled, int requiredTotal, Instant modifiedAt) {
}
