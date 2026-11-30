package com.pawelec97.catalog.product.web.dto;

import com.pawelec97.catalog.product.domain.ProductStatus;
import java.util.List;
import java.util.Map;

/**
 * {@code POST /api/products} i {@code PUT /api/products/{id}}. {@code version} (tylko w {@code PUT}) to wersja
 * odczytana przy otwarciu formularza; {@code attributes}: attributeId → wartości.
 */
public record ProductSaveRequest(Long version, String ean, String name, Long categoryId, ProductStatus status,
                                 Map<Long, List<AttributeValueDto>> attributes) {
}
