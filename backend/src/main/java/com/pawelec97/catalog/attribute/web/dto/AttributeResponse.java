package com.pawelec97.catalog.attribute.web.dto;

import com.pawelec97.catalog.attribute.domain.AttributeType;

/** Atrybut do wyboru w filtrze listy i w zmianie masowej; {@code dictionaryId} tylko dla słownikowych. */
public record AttributeResponse(long id, String code, String name, AttributeType type, boolean multiValue,
                                Long dictionaryId) {
}
