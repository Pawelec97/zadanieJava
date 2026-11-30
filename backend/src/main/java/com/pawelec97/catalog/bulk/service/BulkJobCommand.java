package com.pawelec97.catalog.bulk.service;

import com.pawelec97.catalog.product.domain.AttributeValue;
import java.util.List;

/**
 * Zlecenie zmiany masowej: atrybut, wartość do ustawienia albo {@code clear}, i dokładnie jeden sposób wyboru
 * produktów — ręcznie wybrane {@code productIds} albo {@code filter} (query string listy, jak w jej adresie).
 */
public record BulkJobCommand(Long attributeId, AttributeValue value, boolean clear,
                             List<Long> productIds, String filter) {
}
