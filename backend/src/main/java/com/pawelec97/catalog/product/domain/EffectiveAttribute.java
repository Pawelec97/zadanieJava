package com.pawelec97.catalog.product.domain;

/**
 * Atrybut obowiązujący produkt w danym liściu: suma przypisań z kategorii i przodków,
 * {@code required} = wymagany gdziekolwiek na ścieżce (FR-005).
 */
public record EffectiveAttribute(long attributeId, boolean required) {
}
