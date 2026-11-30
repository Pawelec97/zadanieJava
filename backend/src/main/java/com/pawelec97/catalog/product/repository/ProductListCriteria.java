package com.pawelec97.catalog.product.repository;

import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.product.domain.ProductStatus;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Kryteria listy produktów (specs/002-product-list/data-model.md „Kryteria listy”).
 * Parsowane z parametrów zapytania HTTP; nieprawidłowe wartości → {@link ValidationException}.
 */
public record ProductListCriteria(Search search, Long categoryId, ProductStatus status,
                                  DictionaryFilter dictionaryFilter,
                                  Sort sort, Direction direction, int page, int size) {

    /** Jedna para (atrybut słownikowy, wartość) — Clarifications Q3. */
    public record DictionaryFilter(long attributeId, long valueId) {
    }

    static final Set<Integer> ALLOWED_SIZES = Set.of(25, 50, 100);
    static final int DEFAULT_SIZE = 50;
    static final int MIN_NAME_QUERY = 3;
    static final int EAN_PREFIX_MIN = 7;

    /**
     * Fraza po interpretacji (Clarifications Q1–Q2): 13 cyfr → EAN dokładnie, 7–12 cyfr → prefiks EAN,
     * inaczej fragment nazwy (≥ 3 znaki).
     */
    public sealed interface Search {
        record Name(String fragment) implements Search {
        }

        record EanExact(String ean) implements Search {
        }

        record EanPrefix(String prefix) implements Search {
        }
    }

    /** Kolumny sortowania z białej listy — do SQL trafia tylko {@link #column}, nigdy tekst z żądania. */
    public enum Sort {
        MODIFIED_AT("modifiedAt", "p.modified_at", Direction.DESC),
        NAME("name", "p.name", Direction.ASC);

        final String param;
        final String column;
        final Direction defaultDirection;

        Sort(String param, String column, Direction defaultDirection) {
            this.param = param;
            this.column = column;
            this.defaultDirection = defaultDirection;
        }
    }

    public enum Direction {
        ASC, DESC
    }

    public int offset() {
        return (page - 1) * size;
    }

    public static ProductListCriteria from(Map<String, String> params) {
        Map<String, String> errors = new LinkedHashMap<>();

        Sort sort = Sort.MODIFIED_AT;
        String sortParam = blankToNull(params.get("sort"));
        if (sortParam != null) {
            sort = null;
            for (Sort candidate : Sort.values()) {
                if (candidate.param.equals(sortParam)) {
                    sort = candidate;
                }
            }
            if (sort == null) {
                errors.put("sort", "NOT_ALLOWED");
                sort = Sort.MODIFIED_AT;
            }
        }

        Direction direction = sort.defaultDirection;
        String dirParam = blankToNull(params.get("dir"));
        if (dirParam != null) {
            switch (dirParam) {
                case "asc" -> direction = Direction.ASC;
                case "desc" -> direction = Direction.DESC;
                default -> errors.put("dir", "NOT_ALLOWED");
            }
        }

        int page = parseInt(params.get("page"), 1, "page", errors);
        if (page < 1) {
            errors.put("page", "MIN_1");
        }
        int size = parseInt(params.get("size"), DEFAULT_SIZE, "size", errors);
        if (!ALLOWED_SIZES.contains(size)) {
            errors.put("size", "NOT_ALLOWED");
        }

        Search search = parseSearch(blankToNull(params.get("q")), errors);

        Long categoryId = null;
        if (blankToNull(params.get("categoryId")) != null) {
            int id = parseInt(params.get("categoryId"), 0, "categoryId", errors);
            if (id >= 1) {
                categoryId = (long) id;
            } else if (!errors.containsKey("categoryId")) {
                errors.put("categoryId", "NOT_FOUND");
            }
        }

        ProductStatus status = null;
        String statusParam = blankToNull(params.get("status"));
        if (statusParam != null) {
            try {
                status = ProductStatus.valueOf(statusParam);
            } catch (IllegalArgumentException e) {
                errors.put("status", "NOT_ALLOWED");
            }
        }

        DictionaryFilter dictionaryFilter = null;
        boolean hasAttribute = blankToNull(params.get("attributeId")) != null;
        boolean hasValue = blankToNull(params.get("valueId")) != null;
        if (hasAttribute != hasValue) {
            errors.put(hasAttribute ? "valueId" : "attributeId", "ATTRIBUTE_AND_VALUE_REQUIRED_TOGETHER");
        } else if (hasAttribute) {
            int attributeId = parseInt(params.get("attributeId"), 0, "attributeId", errors);
            int valueId = parseInt(params.get("valueId"), 0, "valueId", errors);
            if (attributeId >= 1 && valueId >= 1) {
                dictionaryFilter = new DictionaryFilter(attributeId, valueId);
            } else {
                errors.putIfAbsent(attributeId < 1 ? "attributeId" : "valueId", "NOT_FOUND");
            }
        }

        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        return new ProductListCriteria(search, categoryId, status, dictionaryFilter, sort, direction, page, size);
    }

    private static Search parseSearch(String q, Map<String, String> errors) {
        if (q == null) {
            return null;
        }
        if (q.chars().allMatch(c -> c >= '0' && c <= '9')) {
            if (q.length() > 13) {
                errors.put("q", "EAN_TOO_LONG");
                return null;
            }
            if (q.length() == 13) {
                return new Search.EanExact(q);
            }
            if (q.length() >= EAN_PREFIX_MIN) {
                return new Search.EanPrefix(q);
            }
        }
        if (q.codePointCount(0, q.length()) < MIN_NAME_QUERY) {
            errors.put("q", "MIN_LENGTH_3");
            return null;
        }
        return new Search.Name(q);
    }

    private static int parseInt(String raw, int defaultValue, String name, Map<String, String> errors) {
        String value = blankToNull(raw);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            errors.put(name, "NOT_A_NUMBER");
            return defaultValue;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
