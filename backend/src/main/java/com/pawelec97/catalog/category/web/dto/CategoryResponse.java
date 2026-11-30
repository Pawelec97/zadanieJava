package com.pawelec97.catalog.category.web.dto;

/** Kategoria z pełną ścieżką nazw („Książki > Fantastyka”); produkty można dodawać tylko do liści. */
public record CategoryResponse(long id, String fullNamePath, boolean leaf) {
}
