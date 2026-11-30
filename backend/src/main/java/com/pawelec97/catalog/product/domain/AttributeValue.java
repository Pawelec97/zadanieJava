package com.pawelec97.catalog.product.domain;

import java.math.BigDecimal;

/**
 * Wartość atrybutu w regułach domenowych — niezależna od JPA, żeby te same reguły
 * mogły wołać zapis produktu i generator (research R5). Ustawione jest co najwyżej jedno pole.
 */
public record AttributeValue(String text, BigDecimal number, Boolean bool, Long dictValueId) {

    public static AttributeValue ofText(String text) {
        return new AttributeValue(text, null, null, null);
    }

    public static AttributeValue ofNumber(BigDecimal number) {
        return new AttributeValue(null, number, null, null);
    }

    public static AttributeValue ofBool(boolean bool) {
        return new AttributeValue(null, null, bool, null);
    }

    public static AttributeValue ofDictValue(long dictValueId) {
        return new AttributeValue(null, null, null, dictValueId);
    }
}
