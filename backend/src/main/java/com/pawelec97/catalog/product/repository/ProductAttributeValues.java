package com.pawelec97.catalog.product.repository;

import java.util.List;

/** Wartości jednego atrybutu produktu (atrybut wielowartościowy ma ich kilka). */
public record ProductAttributeValues(long attributeId, List<LabeledAttributeValue> values) {
}
