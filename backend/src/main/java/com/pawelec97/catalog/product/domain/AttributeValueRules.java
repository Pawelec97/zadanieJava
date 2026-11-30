package com.pawelec97.catalog.product.domain;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Jedno miejsce reguły „uzupełniony” i kompletności (konstytucja I). Woła je zapis produktu
 * i generator — dlatego bez zależności od JPA i Springa.
 */
public final class AttributeValueRules {

    private AttributeValueRules() {
    }

    /**
     * FR-014: uzupełniony, gdy jest co najmniej jedna wartość niepusta. {@code false} i {@code 0}
     * są uzupełnione; {@code null}, pusta lista, {@code ""} i tekst z samych białych znaków — nie.
     */
    public static boolean isFilled(List<AttributeValue> values) {
        return values != null && values.stream().anyMatch(AttributeValueRules::isFilled);
    }

    private static boolean isFilled(AttributeValue value) {
        if (value == null) {
            return false;
        }
        return value.bool() != null
                || value.number() != null
                || value.dictValueId() != null
                || hasNonWhitespace(value.text());
    }

    /** Spacja nierozdzielająca (U+00A0) też jest „białym znakiem”, choć {@link String#isBlank()} jej nie łapie. */
    private static boolean hasNonWhitespace(String text) {
        return text != null
                && text.codePoints().anyMatch(cp -> !Character.isWhitespace(cp) && !Character.isSpaceChar(cp));
    }

    /** FR-017: liczba uzupełnionych wymaganych atrybutów / liczba wymaganych. */
    public static Completeness completeness(Collection<EffectiveAttribute> effectiveAttributes,
                                            Map<Long, List<AttributeValue>> valuesByAttribute) {
        List<Long> required = requiredAttributeIds(effectiveAttributes);
        int filled = (int) required.stream()
                .filter(id -> isFilled(valuesByAttribute.get(id)))
                .count();
        return new Completeness(filled, required.size());
    }

    /** Wymagane atrybuty bez wartości — podstawa błędów per pole przy odrzuceniu ACTIVE (FR-015). */
    public static List<Long> missingRequired(Collection<EffectiveAttribute> effectiveAttributes,
                                             Map<Long, List<AttributeValue>> valuesByAttribute) {
        return requiredAttributeIds(effectiveAttributes).stream()
                .filter(id -> !isFilled(valuesByAttribute.get(id)))
                .toList();
    }

    private static List<Long> requiredAttributeIds(Collection<EffectiveAttribute> effectiveAttributes) {
        return effectiveAttributes.stream()
                .filter(EffectiveAttribute::required)
                .map(EffectiveAttribute::attributeId)
                .toList();
    }

    public record Completeness(int filled, int total) {

        public boolean isComplete() {
            return filled == total;
        }
    }
}
