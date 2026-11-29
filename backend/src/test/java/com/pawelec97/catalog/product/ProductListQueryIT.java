package com.pawelec97.catalog.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pawelec97.catalog.TestcontainersConfiguration;
import com.pawelec97.catalog.product.ProductListQuery.ProductListItem;
import com.pawelec97.catalog.product.ProductListQuery.ProductListResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Poprawność zapytania listy (spec 002). Działa na małym zbiorze z generatora (1000 produktów)
 * i własnych produktach z id od 920 000; transakcja wycofywana po każdym teście.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ProductListQueryIT {

    /** Wspólny moment modyfikacji „z przyszłości” — te produkty są na początku domyślnego sortowania. */
    static final String SAME_MOMENT = "2030-01-01T00:00:00Z";

    @Autowired
    ProductListQuery query;

    @Autowired
    JdbcTemplate jdbc;

    long leafId;

    @BeforeEach
    void fixture() {
        leafId = jdbc.queryForObject("SELECT min(id) FROM category WHERE is_leaf", Long.class);
        for (long id = 920_001; id <= 920_005; id++) {
            insertProduct(id, "Identyczny moment " + id, SAME_MOMENT);
        }
    }

    // --- US1: strony, licznik, stabilna kolejność ---

    @Test
    void walkingAllPagesReturnsEveryProductExactlyOnce() {
        long expected = jdbc.queryForObject("SELECT count(*) FROM product", Long.class);
        List<Long> seen = new ArrayList<>();
        int page = 1;
        ProductListResult result;
        do {
            result = query.find(criteria(Map.of("page", String.valueOf(page), "size", "100")));
            assertThat(result.total()).isEqualTo(expected);
            result.items().forEach(item -> seen.add(item.id()));
            page++;
        } while (!result.items().isEmpty());

        assertThat(seen).hasSize((int) expected).doesNotHaveDuplicates();
    }

    @Test
    void defaultOrderIsNewestFirstWithIdAsTiebreaker() {
        ProductListResult first = query.find(criteria(Map.of("size", "25")));

        assertThat(first.items()).extracting(ProductListItem::id)
                .startsWith(920_005L, 920_004L, 920_003L, 920_002L, 920_001L);
        assertThat(first.items().getFirst().categoryPath()).isNotBlank();
        assertThat(first.page()).isEqualTo(1);
        assertThat(first.size()).isEqualTo(25);
    }

    @Test
    void pageBeyondRangeIsEmptyButKeepsTotal() {
        ProductListResult result = query.find(criteria(Map.of("page", "100000")));

        assertThat(result.items()).isEmpty();
        assertThat(result.total()).isPositive();
    }

    @Test
    void invalidPagingParametersAreRejectedPerParameter() {
        assertThatThrownBy(() -> ProductListCriteria.from(Map.of("page", "0", "size", "33", "sort", "ean")))
                .isInstanceOf(ListParametersException.class)
                .satisfies(e -> assertThat(((ListParametersException) e).errors()).containsOnly(
                        Map.entry("page", "MIN_1"), Map.entry("size", "NOT_ALLOWED"), Map.entry("sort", "NOT_ALLOWED")));
    }

    private ProductListCriteria criteria(Map<String, String> params) {
        return ProductListCriteria.from(new HashMap<>(params));
    }

    private void insertProduct(long id, String name, String modifiedAt) {
        String first12 = "%012d".formatted(id);
        jdbc.update("""
                INSERT INTO product (id, ean, name, category_id, status, version, modified_at, required_filled, required_total)
                VALUES (?, ?, ?, ?, 'DRAFT', 0, ?::timestamptz, 0, 0)
                """, id, first12 + Ean13.checkDigit(first12), name, leafId, modifiedAt);
    }
}
