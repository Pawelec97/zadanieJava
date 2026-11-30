package com.pawelec97.catalog.category.service;

import com.pawelec97.catalog.attribute.domain.AttributeType;
import com.pawelec97.catalog.category.repository.AttributeOrigin;
import com.pawelec97.catalog.category.repository.EffectiveAttributeDefinition;

/** Pole formularza: atrybut obowiązujący w kategorii i kategoria, z której pochodzi. */
public record AttributeField(long attributeId, String code, String name, AttributeType type,
                             boolean multiValue, boolean required, Long dictionaryId,
                             long originCategoryId, String originCategoryName, int originLevel) {

    static AttributeField of(EffectiveAttributeDefinition d, AttributeOrigin origin) {
        return new AttributeField(d.attributeId(), d.code(), d.name(), d.type(), d.multiValue(), d.required(),
                d.dictionaryId(), origin.categoryId(), origin.categoryName(), origin.level());
    }
}
