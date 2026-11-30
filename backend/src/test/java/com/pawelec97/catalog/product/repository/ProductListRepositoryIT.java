package com.pawelec97.catalog.product.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pawelec97.catalog.TestcontainersConfiguration;
import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.product.domain.Ean13;
import com.pawelec97.catalog.product.domain.ProductStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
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
class ProductListRepositoryIT {

    /** Wspólny moment modyfikacji „z przyszłości” — te produkty są na początku domyślnego sortowania. */
    static final String SAME_MOMENT = "2030-01-01T00:00:00Z";

    @Autowired
    ProductListRepository repository;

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
        ProductPage result;
        do {
            result = repository.findPage(criteria(Map.of("page", String.valueOf(page), "size", "100")));
            assertThat(result.total()).isEqualTo(expected);
            result.items().forEach(item -> seen.add(item.id()));
            page++;
        } while (!result.items().isEmpty());

        assertThat(seen).hasSize((int) expected).doesNotHaveDuplicates();
    }

    @Test
    void defaultOrderIsNewestFirstWithIdAsTiebreaker() {
        ProductPage first = repository.findPage(criteria(Map.of("size", "25")));

        assertThat(first.items()).extracting(ProductListItem::id)
                .startsWith(920_005L, 920_004L, 920_003L, 920_002L, 920_001L);
        assertThat(first.items().getFirst().categoryPath()).isNotBlank();
        assertThat(first.page()).isEqualTo(1);
        assertThat(first.size()).isEqualTo(25);
    }

    @Test
    void pageBeyondRangeIsEmptyButKeepsTotal() {
        ProductPage result = repository.findPage(criteria(Map.of("page", "100000")));

        assertThat(result.items()).isEmpty();
        assertThat(result.total()).isPositive();
    }

    @Test
    void invalidPagingParametersAreRejectedPerParameter() {
        assertThatThrownBy(() -> ProductListCriteria.from(Map.of("page", "0", "size", "33", "sort", "ean")))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors()).containsOnly(
                        Map.entry("page", "MIN_1"), Map.entry("size", "NOT_ALLOWED"), Map.entry("sort", "NOT_ALLOWED")));
    }

    // --- US2: fraza nazwy, EAN, prefiks EAN ---

    @Test
    void nameFragmentMatchesAnywhereIgnoringCase() {
        insertProduct(920_101, "Harry i kamień", SAME_MOMENT);
        insertProduct(920_102, "Kamień milowy", SAME_MOMENT);

        assertThat(idsFor("q", "kamień")).contains(920_101L, 920_102L);
        assertThat(idsFor("q", "HARRY")).contains(920_101L).doesNotContain(920_102L);
        assertThat(idsFor("q", "amie")).contains(920_101L, 920_102L);   // fragment w środku słowa
        assertThat(namesFor("q", "amie")).allSatisfy(name -> assertThat(name.toLowerCase()).contains("amie"));
    }

    @Test
    void likeWildcardsInPhraseAreTakenLiterally() {
        insertProduct(920_111, "Bawełna 100% organiczna", SAME_MOMENT);
        insertProduct(920_112, "Bawełna 1000 sztuk", SAME_MOMENT);
        insertProduct(920_113, "Under_score", SAME_MOMENT);
        insertProduct(920_114, "UnderXscore", SAME_MOMENT);

        assertThat(idsFor("q", "100%")).contains(920_111L).doesNotContain(920_112L);
        assertThat(idsFor("q", "r_s")).contains(920_113L).doesNotContain(920_114L);
    }

    @Test
    void thirteenDigitsFindExactEan() {
        String ean = insertProduct(920_121, "Po EAN-ie", SAME_MOMENT);

        ProductPage result = repository.findPage(criteria(Map.of("q", ean)));

        assertThat(result.items()).extracting(ProductListItem::id).containsExactly(920_121L);
        assertThat(result.total()).isEqualTo(1);
    }

    @Test
    void sevenToTwelveDigitsFindEanPrefixIncludingNinesCarry() {
        insertProductWithEan(920_131, "Prefiks wewnątrz", eanWith("499999912345"));
        insertProductWithEan(920_132, "Prefiks na granicy", eanWith("500000000001"));

        assertThat(eansFor("q", "4999999")).contains(eanWith("499999912345"))
                .allSatisfy(e -> assertThat(e).startsWith("4999999"))
                .doesNotContain(eanWith("500000000001"));
        assertThat(eansFor("q", "5000000")).contains(eanWith("500000000001"))
                .allSatisfy(e -> assertThat(e).startsWith("5000000"));
    }

    @Test
    void shortDigitStringsAreSearchedAsNameFragment() {
        insertProduct(920_141, "Model 12345 Pro", SAME_MOMENT);

        assertThat(idsFor("q", "12345")).contains(920_141L);
    }

    @Test
    void invalidPhrasesAreRejected() {
        assertThatThrownBy(() -> ProductListCriteria.from(Map.of("q", "ab")))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors()).containsEntry("q", "MIN_LENGTH_3"));
        assertThatThrownBy(() -> ProductListCriteria.from(Map.of("q", "59012341234570")))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors()).containsEntry("q", "EAN_TOO_LONG"));
    }

    @Test
    void nextPrefixCarriesAndStopsAtAllNines() {
        assertThat(ProductFilterSql.nextPrefix("5901234")).isEqualTo("5901235");
        assertThat(ProductFilterSql.nextPrefix("0019999")).isEqualTo("0020000");
        assertThat(ProductFilterSql.nextPrefix("9999999")).isNull();
    }

    // --- US3: kategoria z poddrzewem i status ---

    /**
     * A (93009) ── A1 (93010, liść)       B (930090, liść) — id B zaczyna się od id A,
     * więc test sprawdza, że '/93009/%' nie łapie '/930090/'.
     */
    private void categoryFixture() {
        jdbc.update("""
                INSERT INTO category (id, parent_id, name, path, full_name_path, is_leaf) VALUES
                  (93009, NULL, 'A', '/93009/', 'A', false),
                  (93010, 93009, 'A1', '/93009/93010/', 'A > A1', true),
                  (930090, NULL, 'B', '/930090/', 'B', true)
                """);
        insertProductIn(920_201, 93010, "ACTIVE");
        insertProductIn(920_202, 93010, "DRAFT");
        insertProductIn(920_203, 930090, "DRAFT");
    }

    @Test
    void ancestorCategoryIncludesWholeSubtreeButNotSiblingWithSimilarId() {
        categoryFixture();

        assertThat(idsFor("categoryId", "93009")).containsExactlyInAnyOrder(920_201L, 920_202L);
        assertThat(idsFor("categoryId", "93010")).containsExactlyInAnyOrder(920_201L, 920_202L);
        assertThat(idsFor("categoryId", "930090")).containsExactly(920_203L);
    }

    @Test
    void statusCombinesWithCategory() {
        categoryFixture();

        ProductPage result = repository.findPage(criteria(Map.of("categoryId", "93009", "status", "DRAFT")));

        assertThat(result.items()).extracting(ProductListItem::id).containsExactly(920_202L);
        assertThat(result.total()).isEqualTo(1);
        assertThat(repository.findPage(criteria(Map.of("status", "ACTIVE"))).items())
                .allSatisfy(item -> assertThat(item.status()).isEqualTo(ProductStatus.ACTIVE));
    }

    @Test
    void unknownCategoryAndStatusAreRejected() {
        assertThatThrownBy(() -> repository.findPage(criteria(Map.of("categoryId", "999999999"))))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors()).containsEntry("categoryId", "NOT_FOUND"));
        assertThatThrownBy(() -> ProductListCriteria.from(Map.of("status", "SOLD")))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors()).containsEntry("status", "NOT_ALLOWED"));
    }

    // --- US4: filtr wartości słownikowej ---

    static final long PUB = 930_001;       // słownikowy, wielowartościowy
    static final long PUB2 = 930_002;      // słownikowy, ten sam słownik
    static final long TEXT_ATTR = 930_003;
    static final long ZNAK = 930_001;
    static final long REBIS = 930_002;
    static final long BAZNA = 930_003;

    /** Atrybuty przypisane do liścia, żeby wartości były poprawne także względem modelu z 001. */
    private void dictionaryFixture() {
        jdbc.update("INSERT INTO dictionary (id, name) VALUES (930001, 'Wydawcy IT')");
        jdbc.update("""
                INSERT INTO dictionary_value (id, dictionary_id, value, normalized_value) VALUES
                  (930001, 930001, 'Znak', 'znak'), (930002, 930001, 'Rebis', 'rebis'), (930003, 930001, 'Bazna', 'bazna')
                """);
        jdbc.update("""
                INSERT INTO attribute (id, code, name, type, multi_value, dictionary_id) VALUES
                  (930001, 'PUB_IT', 'Wydawnictwo', 'DICTIONARY', true, 930001),
                  (930002, 'PUB2_IT', 'Wydawca', 'DICTIONARY', false, 930001),
                  (930003, 'TEXT_IT', 'Opis', 'TEXT', false, NULL)
                """);
        insertProduct(920_401, "Z dwoma wydawcami", SAME_MOMENT);
        insertProduct(920_402, "Znak w innym atrybucie", SAME_MOMENT);
        insertProduct(920_403, "Tylko Rebis", SAME_MOMENT);
        insertValue(920_401, PUB, ZNAK);
        insertValue(920_401, PUB, REBIS);
        insertValue(920_402, PUB2, ZNAK);
        insertValue(920_403, PUB, REBIS);
    }

    @Test
    void dictionaryFilterMatchesValueInThatAttributeOnlyAndWithoutDuplicateRows() {
        dictionaryFixture();

        assertThat(idsFor(Map.of("attributeId", "930001", "valueId", "930001"))).containsExactly(920_401L);
        assertThat(idsFor(Map.of("attributeId", "930002", "valueId", "930001"))).containsExactly(920_402L);
        ProductPage rebis = repository.findPage(criteria(Map.of("attributeId", "930001", "valueId", "930002")));
        assertThat(rebis.items()).extracting(ProductListItem::id).containsExactlyInAnyOrder(920_401L, 920_403L);
        assertThat(rebis.total()).isEqualTo(2);   // wielowartościowy atrybut nie mnoży wierszy ani licznika
    }

    @Test
    void dictionaryFilterCombinesWithCategory() {
        dictionaryFixture();
        categoryFixture();
        insertValue(920_201, PUB, ZNAK);

        assertThat(idsFor(Map.of("attributeId", "930001", "valueId", "930001", "categoryId", "93009")))
                .containsExactly(920_201L);
    }

    @Test
    void invalidDictionaryFilterIsRejected() {
        dictionaryFixture();
        jdbc.update("INSERT INTO dictionary (id, name) VALUES (930002, 'Inny słownik')");
        jdbc.update("INSERT INTO dictionary_value (id, dictionary_id, value, normalized_value) VALUES (930009, 930002, 'Obcy', 'obcy')");

        assertThat(errorsFor(Map.of("attributeId", "930001"))).containsEntry("valueId", "ATTRIBUTE_AND_VALUE_REQUIRED_TOGETHER");
        assertThat(errorsFor(Map.of("attributeId", "930001", "valueId", "930009")))
                .containsEntry("valueId", "VALUE_NOT_IN_DICTIONARY");
        assertThat(errorsFor(Map.of("attributeId", "930003", "valueId", "930001")))
                .containsEntry("attributeId", "NOT_DICTIONARY_ATTRIBUTE");
        assertThat(errorsFor(Map.of("attributeId", "999999999", "valueId", "930001")))
                .containsEntry("attributeId", "NOT_FOUND");
    }

    private Map<String, String> errorsFor(Map<String, String> params) {
        try {
            repository.findPage(criteria(params));
        } catch (ValidationException e) {
            return e.errors();
        }
        throw new AssertionError("Expected ValidationException for " + params);
    }

    private List<Long> idsFor(Map<String, String> params) {
        Map<String, String> withSize = new HashMap<>(params);
        withSize.put("size", "100");
        return repository.findPage(criteria(withSize)).items().stream().map(ProductListItem::id).toList();
    }

    private void insertValue(long productId, long attributeId, long dictValueId) {
        jdbc.update("""
                INSERT INTO product_attribute_value (id, product_id, attribute_id, dict_value_id)
                VALUES (nextval('product_attribute_value_seq'), ?, ?, ?)
                """, productId, attributeId, dictValueId);
    }

    // --- US5: sortowanie z id jako tiebreakerem ---

    @Test
    void sortsByNameInBothDirections() {
        List<String> asc = namesFor(Map.of("sort", "name", "size", "100"));
        List<String> desc = namesFor(Map.of("sort", "name", "dir", "desc", "size", "100"));

        assertThat(asc).isSortedAccordingTo(databaseOrder());
        assertThat(desc).isSortedAccordingTo(databaseOrder().reversed());
    }

    @Test
    void identicalNamesKeepStableOrderAcrossPages() {
        // 7 produktów o tej samej nazwie na granicy stron (rozmiar 25) — żaden nie może się powtórzyć ani zniknąć.
        for (long id = 920_301; id <= 920_307; id++) {
            insertProduct(id, "Aaaa identyczna nazwa", SAME_MOMENT);
        }
        for (String dir : List.of("asc", "desc")) {
            List<Long> order = new ArrayList<>();
            int page = 1;
            ProductPage result;
            do {
                result = repository.findPage(criteria(Map.of("sort", "name", "dir", dir, "size", "25", "page", String.valueOf(page))));
                result.items().stream().filter(i -> i.id() >= 920_301 && i.id() <= 920_307)
                        .forEach(i -> order.add(i.id()));
                page++;
            } while (!result.items().isEmpty());

            List<Long> expected = new ArrayList<>(List.of(920_301L, 920_302L, 920_303L, 920_304L, 920_305L, 920_306L, 920_307L));
            if (dir.equals("desc")) {
                Collections.reverse(expected);
            }
            assertThat(order).as("kolejność %s", dir).containsExactlyElementsOf(expected);
        }
    }

    /** Porządek nazw taki jak w bazie (kolacja en_US.utf8, Clarifications Q5) — porównujemy SQL-em. */
    private Comparator<String> databaseOrder() {
        return (a, b) -> jdbc.queryForObject("SELECT CASE WHEN ?::text < ?::text THEN -1 WHEN ?::text = ?::text THEN 0 ELSE 1 END",
                Integer.class, a, b, a, b);
    }

    private List<String> namesFor(Map<String, String> params) {
        return repository.findPage(criteria(params)).items().stream().map(ProductListItem::name).toList();
    }

    private void insertProductIn(long id, long categoryId, String status) {
        jdbc.update("""
                INSERT INTO product (id, ean, name, category_id, status, version, modified_at, required_filled, required_total)
                VALUES (?, ?, ?, ?, ?, 0, ?::timestamptz, 0, 0)
                """, id, eanWith("%012d".formatted(id)), "Produkt " + id, categoryId, status, SAME_MOMENT);
    }

    private List<Long> idsFor(String param, String value) {
        return repository.findPage(criteria(Map.of(param, value, "size", "100"))).items().stream()
                .map(ProductListItem::id).toList();
    }

    private List<String> namesFor(String param, String value) {
        return repository.findPage(criteria(Map.of(param, value, "size", "100"))).items().stream()
                .map(ProductListItem::name).toList();
    }

    private List<String> eansFor(String param, String value) {
        return repository.findPage(criteria(Map.of(param, value, "size", "100"))).items().stream()
                .map(ProductListItem::ean).toList();
    }

    private static String eanWith(String first12) {
        return first12 + Ean13.checkDigit(first12);
    }

    private void insertProductWithEan(long id, String name, String ean) {
        jdbc.update("""
                INSERT INTO product (id, ean, name, category_id, status, version, modified_at, required_filled, required_total)
                VALUES (?, ?, ?, ?, 'DRAFT', 0, ?::timestamptz, 0, 0)
                """, id, ean, name, leafId, SAME_MOMENT);
    }

    private ProductListCriteria criteria(Map<String, String> params) {
        return ProductListCriteria.from(new HashMap<>(params));
    }

    /** @return EAN wstawionego produktu (z id, z zerami wiodącymi) */
    private String insertProduct(long id, String name, String modifiedAt) {
        String ean = eanWith("%012d".formatted(id));
        jdbc.update("""
                INSERT INTO product (id, ean, name, category_id, status, version, modified_at, required_filled, required_total)
                VALUES (?, ?, ?, ?, 'DRAFT', 0, ?::timestamptz, 0, 0)
                """, id, ean, name, leafId, modifiedAt);
        return ean;
    }
}
