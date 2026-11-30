package com.pawelec97.catalog.category.repository;

import com.pawelec97.catalog.attribute.domain.AttributeType;

/**
 * Atrybut obowiązujący produkt w kategorii: przypisany do niej albo do któregoś z przodków;
 * {@code required} — wymagany gdziekolwiek na ścieżce (FR-005).
 */
public record EffectiveAttributeDefinition(long attributeId, String code, String name, AttributeType type,
                                           boolean multiValue, Long dictionaryId, boolean required) {
}
