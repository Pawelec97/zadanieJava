package com.pawelec97.catalog.category.repository;

/** Kategoria, z której pochodzi atrybut; {@code level} rośnie od korzenia w dół ścieżki. */
public record AttributeOrigin(long categoryId, String categoryName, int level) {
}
