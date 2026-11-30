package com.pawelec97.catalog.product.repository;

import com.pawelec97.catalog.product.domain.ProductStatus;
import java.time.Instant;
import java.util.List;

/** Produkt do formularza: dane produktu, ścieżka kategorii i wszystkie wartości atrybutów z etykietami. */
public record ProductDetails(long id, String ean, String name, ProductStatus status, long version,
                             long categoryId, String categoryPath, int requiredFilled, int requiredTotal,
                             Instant modifiedAt, List<ProductAttributeValues> attributes) {

    ProductDetails withAttributes(List<ProductAttributeValues> values) {
        return new ProductDetails(id, ean, name, status, version, categoryId, categoryPath,
                requiredFilled, requiredTotal, modifiedAt, values);
    }
}
