package com.pawelec97.catalog.product;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Produkt do formularza (003, research R3): dwa zapytania niezależnie od liczby atrybutów — produkt z kategorią
 * i wszystkie wartości z etykietami słownika (bez N+1). Liczby jako tekst dziesiętny (bez utraty precyzji w JS).
 */
@Component
public class ProductDetailsQuery {

    private final JdbcTemplate jdbc;

    public ProductDetailsQuery(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ProductDetails> find(long id) {
        List<ProductDetails> products = jdbc.query("""
                SELECT p.id, p.ean, p.name, p.status, p.version, p.category_id, c.full_name_path,
                       p.required_filled, p.required_total, p.modified_at
                FROM product p JOIN category c ON c.id = p.category_id
                WHERE p.id = ?
                """, (rs, i) -> new ProductDetails(
                rs.getLong("id"), rs.getString("ean"), rs.getString("name"),
                ProductStatus.valueOf(rs.getString("status")), rs.getLong("version"),
                rs.getLong("category_id"), rs.getString("full_name_path"),
                rs.getInt("required_filled"), rs.getInt("required_total"),
                rs.getTimestamp("modified_at").toInstant(), List.of()), id);
        if (products.isEmpty()) {
            return Optional.empty();
        }

        Map<Long, List<ValueJson>> byAttribute = new LinkedHashMap<>();
        jdbc.query("""
                SELECT v.attribute_id, v.value_text, v.value_num, v.value_bool, v.dict_value_id, dv.value AS label
                FROM product_attribute_value v
                LEFT JOIN dictionary_value dv ON dv.id = v.dict_value_id
                WHERE v.product_id = ?
                ORDER BY v.attribute_id, v.id
                """, rs -> {
            BigDecimal number = rs.getBigDecimal("value_num");
            byAttribute.computeIfAbsent(rs.getLong("attribute_id"), k -> new ArrayList<>()).add(new ValueJson(
                    rs.getString("value_text"),
                    number == null ? null : number.stripTrailingZeros().toPlainString(),
                    (Boolean) rs.getObject("value_bool"),
                    rs.getObject("dict_value_id", Long.class),
                    rs.getString("label")));
        }, id);

        List<AttributeValues> attributes = byAttribute.entrySet().stream()
                .map(e -> new AttributeValues(e.getKey(), e.getValue()))
                .toList();
        return Optional.of(products.getFirst().withAttributes(attributes));
    }

    public record ProductDetails(long id, String ean, String name, ProductStatus status, long version,
                                 long categoryId, String categoryPath, int requiredFilled, int requiredTotal,
                                 Instant modifiedAt, List<AttributeValues> attributes) {

        ProductDetails withAttributes(List<AttributeValues> values) {
            return new ProductDetails(id, ean, name, status, version, categoryId, categoryPath,
                    requiredFilled, requiredTotal, modifiedAt, values);
        }
    }

    public record AttributeValues(long attributeId, List<ValueJson> values) {
    }

    /** Jedna wartość w JSON (odczyt i zapis): ustawione dokładnie jedno pole; {@code label} tylko w odczycie. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ValueJson(String text, String number, Boolean bool, Long dictValueId, String label) {

        /** Do reguł domenowych; liczba z tekstu dziesiętnego ({@link NumberFormatException} → {@code WRONG_TYPE}). */
        public AttributeValue toAttributeValue() {
            BigDecimal parsed = number == null ? null : new BigDecimal(number.strip());
            return new AttributeValue(text, parsed, bool, dictValueId);
        }
    }
}
