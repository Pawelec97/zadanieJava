package com.pawelec97.catalog.product.repository;

import java.util.List;

/** Strona listy i liczba wszystkich produktów spełniających kryteria. */
public record ProductPage(List<ProductListItem> items, int page, int size, long total) {
}
