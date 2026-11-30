package com.pawelec97.catalog.product.service;

import com.pawelec97.catalog.product.domain.AttributeValue;
import com.pawelec97.catalog.product.domain.ProductStatus;
import java.util.List;
import java.util.Map;

/**
 * Żądanie zapisu produktu — wspólne dla formularza (003) i zmiany masowej (004).
 * {@code id == null} → nowy produkt; przy edycji {@code version} to wersja odczytana przy
 * otwarciu formularza (ochrona przed nadpisaniem cudzej zmiany).
 * {@code values}: attributeId → wartości (atrybut jednowartościowy: lista z jednym elementem).
 */
public record ProductCommand(
        Long id,
        Long version,
        String ean,
        String name,
        Long categoryId,
        ProductStatus status,
        Map<Long, List<AttributeValue>> values) {
}
