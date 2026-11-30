package com.pawelec97.catalog.product.service;

import com.pawelec97.catalog.attribute.AttributeType;
import com.pawelec97.catalog.category.EffectiveAttributesQuery.EffectiveAttributeDefinition;
import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.product.domain.AttributeValue;
import com.pawelec97.catalog.product.domain.AttributeValueRules;
import com.pawelec97.catalog.product.domain.Ean13;
import com.pawelec97.catalog.product.domain.EffectiveAttribute;
import com.pawelec97.catalog.product.domain.ProductStatus;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Jedyna walidacja zapisu produktu (konstytucja I, FR-013, FR-015, FR-016). Czysta — wszystko,
 * czego potrzebuje z bazy (efektywne atrybuty, słownik wartości), dostaje w argumentach.
 * Zbiera wszystkie błędy naraz, żeby formularz mógł pokazać je przy polach.
 * Publiczna tylko {@link #checkValue} — reguła typu wartości dla definicji zmiany masowej (004, research R5).
 */
public final class ProductValidator {

    static final int NAME_MAX = 255;
    static final int TEXT_MAX = 1000;
    static final int NUMBER_SCALE_MAX = 4;
    static final int NUMBER_INTEGER_DIGITS_MAX = 15;   // numeric(19,4)

    private ProductValidator() {
    }

    /**
     * @param dictionaryOfValue dictValueId → dictionaryId dla wartości słownikowych z żądania
     * @return wartości po oczyszczeniu: bez pustych tekstów, bez powtórzeń w atrybutach wielowartościowych
     */
    static Map<Long, List<AttributeValue>> validate(ProductCommand command,
                                                    boolean categoryIsLeaf,
                                                    List<EffectiveAttributeDefinition> effective,
                                                    Map<Long, Long> dictionaryOfValue) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (!categoryIsLeaf) {
            errors.put("categoryId", "NOT_LEAF");   // FR-011: produkty tylko w liściach
        }
        if (command.name() == null || command.name().isBlank()) {
            errors.put("name", "REQUIRED");
        } else if (command.name().length() > NAME_MAX) {
            errors.put("name", "TOO_LONG");
        }
        if (!Ean13.isValid(command.ean())) {
            errors.put("ean", "INVALID");             // 13 cyfr + cyfra kontrolna (Clarifications Q3)
        }
        if (command.status() == null) {
            errors.put("status", "REQUIRED");
        }

        Map<Long, EffectiveAttributeDefinition> byId = effective.stream()
                .collect(Collectors.toMap(EffectiveAttributeDefinition::attributeId, Function.identity()));
        Map<Long, List<AttributeValue>> cleaned = new LinkedHashMap<>();

        Map<Long, List<AttributeValue>> requested = command.values() == null ? Map.of() : command.values();
        requested.forEach((attributeId, values) -> {
            EffectiveAttributeDefinition attribute = byId.get(attributeId);
            if (attribute == null) {
                errors.put("attributes." + attributeId, "ATTRIBUTE_NOT_IN_CATEGORY");
                return;
            }
            String field = "attributes." + attribute.code();
            List<AttributeValue> kept = clean(values);
            if (!attribute.multiValue() && kept.size() > 1) {
                errors.put(field, "SINGLE_VALUE");
                return;
            }
            for (AttributeValue value : kept) {
                String error = checkValue(attribute, value, dictionaryOfValue);
                if (error != null) {
                    errors.put(field, error);
                    return;
                }
            }
            if (!kept.isEmpty()) {
                cleaned.put(attributeId, kept);
            }
        });

        // Niezmiennik ACTIVE — ta sama reguła co w generatorze (AttributeValueRules).
        if (command.status() == ProductStatus.ACTIVE) {
            List<EffectiveAttribute> rules = toRules(effective);
            for (Long missing : AttributeValueRules.missingRequired(rules, cleaned)) {
                errors.putIfAbsent("attributes." + byId.get(missing).code(), "REQUIRED_FOR_ACTIVE");
            }
        }

        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        return cleaned;
    }

    static List<EffectiveAttribute> toRules(List<EffectiveAttributeDefinition> effective) {
        return effective.stream()
                .map(a -> new EffectiveAttribute(a.attributeId(), a.required()))
                .toList();
    }

    /** Pusty tekst nie jest wartością (FR-014) — nie zapisujemy go; powtórzenia zapisujemy raz. */
    private static List<AttributeValue> clean(List<AttributeValue> values) {
        if (values == null) {
            return List.of();
        }
        LinkedHashSet<AttributeValue> distinct = new LinkedHashSet<>();
        for (AttributeValue value : values) {
            if (value != null && AttributeValueRules.isFilled(List.of(value))) {
                distinct.add(value);
            }
        }
        return new ArrayList<>(distinct);
    }

    private static String checkValue(EffectiveAttributeDefinition attribute, AttributeValue value,
                                     Map<Long, Long> dictionaryOfValue) {
        return checkValue(attribute.type(), attribute.dictionaryId(), value, dictionaryOfValue);
    }

    /**
     * Jedna niepusta wartość względem typu atrybutu. Publiczna, bo tę samą regułę stosuje zmiana masowa
     * do wartości z definicji operacji (004, research R5).
     *
     * @param dictionaryId słownik atrybutu ({@code null} dla atrybutów niesłownikowych)
     * @param dictionaryOfValue dictValueId → dictionaryId (potrzebne tylko dla wartości słownikowej)
     * @return kod błędu albo {@code null}, gdy wartość poprawna
     */
    public static String checkValue(AttributeType type, Long dictionaryId, AttributeValue value,
                                    Map<Long, Long> dictionaryOfValue) {
        if (!hasOnlyFieldFor(type, value)) {
            return "WRONG_TYPE";
        }
        return switch (type) {
            case TEXT -> value.text().length() > TEXT_MAX ? "TOO_LONG" : null;
            case NUMBER -> checkNumber(value.number());
            case BOOLEAN -> null;
            case DICTIONARY -> dictionaryId.equals(dictionaryOfValue.get(value.dictValueId()))
                    ? null
                    : "DICTIONARY_VALUE_NOT_ALLOWED";
        };
    }

    /** Odrzucamy, a nie zaokrąglamy (Clarifications Q4). */
    private static String checkNumber(BigDecimal number) {
        BigDecimal normalized = number.stripTrailingZeros();
        if (normalized.scale() > NUMBER_SCALE_MAX) {
            return "TOO_MANY_DECIMALS";
        }
        if (normalized.precision() - normalized.scale() > NUMBER_INTEGER_DIGITS_MAX) {
            return "NUMBER_TOO_LARGE";
        }
        return null;
    }

    private static boolean hasOnlyFieldFor(AttributeType type, AttributeValue v) {
        int set = (v.text() != null ? 1 : 0) + (v.number() != null ? 1 : 0)
                + (v.bool() != null ? 1 : 0) + (v.dictValueId() != null ? 1 : 0);
        if (set != 1) {
            return false;
        }
        return switch (type) {
            case TEXT -> v.text() != null;
            case NUMBER -> v.number() != null;
            case BOOLEAN -> v.bool() != null;
            case DICTIONARY -> v.dictValueId() != null;
        };
    }
}
