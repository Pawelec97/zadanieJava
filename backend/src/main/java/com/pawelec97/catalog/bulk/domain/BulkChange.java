package com.pawelec97.catalog.bulk.domain;

import com.pawelec97.catalog.product.domain.AttributeValue;

/** Co operacja zmienia: wartość atrybutu do ustawienia; {@code value == null} — wyczyść wartość atrybutu. */
public record BulkChange(long attributeId, AttributeValue value) {

    public boolean clear() {
        return value == null;
    }
}
