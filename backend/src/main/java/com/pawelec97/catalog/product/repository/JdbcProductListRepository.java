package com.pawelec97.catalog.product.repository;

import com.pawelec97.catalog.product.domain.ProductStatus;
import java.util.List;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Zapytanie listy (research R1, decyzja D1): ręcznie składany SQL 1:1 z tym, co mierzymy w
 * EXPLAIN ANALYZE. Kolumna sortowania tylko z enuma, warunki z {@link ProductFilterSql}.
 * Dwa zapytania: strona (ORDER BY + LIMIT/OFFSET) i dokładny licznik z tym samym WHERE.
 * Ścieżka kategorii zdenormalizowana w {@code category.full_name_path} — bez N+1.
 */
@Repository
public class JdbcProductListRepository implements ProductListRepository {

    private static final String SELECT = """
            SELECT p.id, p.name, p.ean, c.full_name_path, p.status,
                   p.required_filled, p.required_total, p.modified_at
            FROM product p
            JOIN category c ON c.id = p.category_id
            """;

    private static final RowMapper<ProductListItem> ROW = (rs, i) -> new ProductListItem(
            rs.getLong("id"),
            rs.getString("name"),
            rs.getString("ean"),
            rs.getString("full_name_path"),
            ProductStatus.valueOf(rs.getString("status")),
            rs.getInt("required_filled"),
            rs.getInt("required_total"),
            rs.getTimestamp("modified_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;
    private final ProductFilterSql filterSql;

    public JdbcProductListRepository(NamedParameterJdbcTemplate jdbc, ProductFilterSql filterSql) {
        this.jdbc = jdbc;
        this.filterSql = filterSql;
    }

    @Override
    public ProductPage findPage(ProductListCriteria criteria) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = filterSql.where(criteria, params);

        // id jako tiebreaker w tym samym kierunku — kolejność całkowita i stabilna (FR-012).
        String direction = criteria.direction().name();
        String orderBy = " ORDER BY " + criteria.sort().column + " " + direction + ", p.id " + direction;
        params.addValue("limit", criteria.size());
        params.addValue("offset", criteria.offset());

        List<ProductListItem> items = jdbc.query(
                SELECT + where + orderBy + " LIMIT :limit OFFSET :offset", params, ROW);
        Long total = jdbc.queryForObject("SELECT count(*) FROM product p" + where, params, Long.class);
        return new ProductPage(items, criteria.page(), criteria.size(), total == null ? 0 : total);
    }
}
