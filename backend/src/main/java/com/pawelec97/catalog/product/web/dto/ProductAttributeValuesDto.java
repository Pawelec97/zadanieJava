package com.pawelec97.catalog.product.web.dto;

import java.util.List;

public record ProductAttributeValuesDto(long attributeId, List<AttributeValueDto> values) {
}
