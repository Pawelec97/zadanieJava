package com.pawelec97.catalog.product.web.mapper;

import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.product.domain.AttributeValue;
import com.pawelec97.catalog.product.repository.LabeledAttributeValue;
import com.pawelec97.catalog.product.web.dto.AttributeValueDto;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.Named;

/**
 * Wartość atrybutu: JSON ↔ reguły domenowe. Liczba w JSON to tekst dziesiętny, w domenie {@link BigDecimal}.
 * Używają go formularz produktu i zmiana masowa.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface AttributeValueMapper {

    @Mapping(target = "number", qualifiedByName = "parseNumber")
    AttributeValue toDomain(AttributeValueDto dto);

    @Mapping(target = "number", qualifiedByName = "formatNumber")
    AttributeValueDto toDto(LabeledAttributeValue value);

    /**
     * attributeId → wartości z żądania. Liczba, która nie jest liczbą, to błąd pola {@code WRONG_TYPE} —
     * zbierane dla wszystkich atrybutów naraz, jak pozostałe błędy formularza.
     */
    default Map<Long, List<AttributeValue>> toDomainValues(Map<Long, List<AttributeValueDto>> attributes) {
        if (attributes == null) {
            return Map.of();
        }
        Map<Long, List<AttributeValue>> values = new LinkedHashMap<>();
        Map<String, String> errors = new LinkedHashMap<>();
        attributes.forEach((attributeId, list) -> {
            try {
                values.put(attributeId, list == null ? List.of() : list.stream().map(this::toDomain).toList());
            } catch (NumberFormatException e) {
                errors.put("attributes." + attributeId, "WRONG_TYPE");
            }
        });
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        return values;
    }

    /** @throws NumberFormatException gdy tekst nie jest liczbą dziesiętną */
    @Named("parseNumber")
    default BigDecimal parseNumber(String number) {
        return number == null ? null : new BigDecimal(number.strip());
    }

    /** Bez zbędnych zer i bez notacji wykładniczej: {@code 12.5000} → {@code "12.5"}, {@code 1E+2} → {@code "100"}. */
    @Named("formatNumber")
    default String formatNumber(BigDecimal number) {
        return number == null ? null : number.stripTrailingZeros().toPlainString();
    }
}
