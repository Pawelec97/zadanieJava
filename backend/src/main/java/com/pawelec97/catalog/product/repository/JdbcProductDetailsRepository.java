package com.pawelec97.catalog.product.repository;

import com.pawelec97.catalog.product.domain.ProductStatus;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Produkt do formularza (003, research R3): dwa zapytania niezależnie od liczby atrybutów — produkt z kategorią
 * i wszystkie wartości z etykietami słownika (bez N+1).
 */
@Repository
public class JdbcProductDetailsRepository implements ProductDetailsRepository {

    private final JdbcTemplate jdbc;

    public JdbcProductDetailsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ProductDetails> findById(long id) {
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

        Map<Long, List<LabeledAttributeValue>> byAttribute = new LinkedHashMap<>();
        jdbc.query("""
                SELECT v.attribute_id, v.value_text, v.value_num, v.value_bool, v.dict_value_id, dv.value AS label
                FROM product_attribute_value v
                LEFT JOIN dictionary_value dv ON dv.id = v.dict_value_id
                WHERE v.product_id = ?
                ORDER BY v.attribute_id, v.id
                """, rs -> {
            byAttribute.computeIfAbsent(rs.getLong("attribute_id"), k -> new ArrayList<>()).add(new LabeledAttributeValue(
                    rs.getString("value_text"),
                    rs.getBigDecimal("value_num"),
                    (Boolean) rs.getObject("value_bool"),
                    rs.getObject("dict_value_id", Long.class),
                    rs.getString("label")));
        }, id);

        List<ProductAttributeValues> attributes = byAttribute.entrySet().stream()
                .map(e -> new ProductAttributeValues(e.getKey(), e.getValue()))
                .toList();
        return Optional.of(products.getFirst().withAttributes(attributes));
    }
}
