package com.pawelec97.catalog.product.repository;

import com.pawelec97.catalog.product.domain.AttributeValue;
import java.math.BigDecimal;

/** Zapisana wartość atrybutu; {@code label} to tekst wartości słownikowej (dla pozostałych typów {@code null}). */
public record LabeledAttributeValue(String text, BigDecimal number, Boolean bool, Long dictValueId, String label) {

    public AttributeValue toAttributeValue() {
        return new AttributeValue(text, number, bool, dictValueId);
    }
}
