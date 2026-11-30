package com.pawelec97.catalog.category.web.dto;

import com.pawelec97.catalog.attribute.domain.AttributeType;

/** Pole formularza produktu; {@code originCategory*} — skąd atrybut pochodzi (formularz grupuje po tym pola). */
public record AttributeFieldResponse(long attributeId, String code, String name, AttributeType type,
                                     boolean multiValue, boolean required, Long dictionaryId,
                                     long originCategoryId, String originCategoryName) {
}
