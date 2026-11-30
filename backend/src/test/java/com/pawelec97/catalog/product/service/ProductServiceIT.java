package com.pawelec97.catalog.product.service;

import static com.pawelec97.catalog.product.domain.AttributeValue.ofBool;
import static com.pawelec97.catalog.product.domain.AttributeValue.ofNumber;
import static com.pawelec97.catalog.product.domain.AttributeValue.ofText;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pawelec97.catalog.TestcontainersConfiguration;
import com.pawelec97.catalog.category.repository.EffectiveAttributeRepository;
import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.product.domain.AttributeValue;
import com.pawelec97.catalog.product.domain.Product;
import com.pawelec97.catalog.product.domain.ProductStatus;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Niezmiennik ACTIVE na ścieżce zapisu (US2). Własne, małe dane (id od 900 000 — poza zakresem
 * generatora); każdy test w transakcji wycofywanej na końcu.
 *
 * <pre>
 * Root (900001)                 AUTHOR  tekst,  wymagany;  SERIES tekst, opcjonalny
 * ├── Leaf (900002, liść)       PAGES   liczba, wymagany
 * │                             EBOOK   tak/nie, wymagany
 * │                             SUBTITLE tekst, opcjonalny
 * └── Leaf2 (900003, liść)      SERIES  wymagany (zaostrzenie opcjonalnego z Root)
 * ORPHAN (900005) — atrybut bez przypisania do tych kategorii
 * </pre>
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ProductServiceIT {

    static final long ROOT = 900001;
    static final long LEAF = 900002;
    static final long AUTHOR = 900001;
    static final long PAGES = 900002;
    static final long EBOOK = 900003;
    static final long SUBTITLE = 900004;
    static final long ORPHAN = 900005;

    @Autowired
    ProductService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager em;

    @BeforeEach
    void fixture() {
        jdbc.update("""
                INSERT INTO category (id, parent_id, name, path, full_name_path, is_leaf) VALUES
                  (900001, NULL, 'Root', '/900001/', 'Root', false),
                  (900002, 900001, 'Leaf', '/900001/900002/', 'Root > Leaf', true),
                  (900003, 900001, 'Leaf2', '/900001/900003/', 'Root > Leaf2', true)
                """);
        jdbc.update("""
                INSERT INTO attribute (id, code, name, type, multi_value, dictionary_id) VALUES
                  (900001, 'AUTHOR', 'Autor', 'TEXT', false, NULL),
                  (900002, 'PAGES', 'Liczba stron', 'NUMBER', false, NULL),
                  (900003, 'EBOOK', 'E-book', 'BOOLEAN', false, NULL),
                  (900004, 'SUBTITLE', 'Podtytuł', 'TEXT', false, NULL),
                  (900005, 'ORPHAN', 'Sierota', 'TEXT', false, NULL),
                  (900006, 'SERIES', 'Seria', 'TEXT', false, NULL)
                """);
        jdbc.update("""
                INSERT INTO category_attribute (category_id, attribute_id, required) VALUES
                  (900001, 900001, true),
                  (900001, 900006, false),
                  (900003, 900006, true),
                  (900002, 900002, true),
                  (900002, 900003, true),
                  (900002, 900004, false)
                """);
    }

    @Test
    void completenessCountsInheritedRequiredAttributes() {
        Product product = service.save(draft(Map.of(
                AUTHOR, List.of(ofText("Kowalski")),
                PAGES, List.of(ofNumber(new BigDecimal("320"))))));

        assertThat(product.getRequiredFilled()).isEqualTo(2);
        assertThat(product.getRequiredTotal()).isEqualTo(3);
        assertThat(storedCompleteness(product.getId())).isEqualTo("2/3");
    }

    @Test
    void activeWithoutAllRequiredIsRejectedWithMissingAttributes() {
        ProductCommand command = command(null, null, ProductStatus.ACTIVE, Map.of(
                AUTHOR, List.of(ofText("Kowalski")),
                PAGES, List.of(ofNumber(new BigDecimal("320")))));

        assertThatThrownBy(() -> service.save(command))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors())
                        .containsExactly(Map.entry("attributes.EBOOK", "REQUIRED_FOR_ACTIVE")));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM product WHERE ean = ?", Long.class, EAN))
                .isZero();
    }

    @Test
    void falseAndZeroCountAsFilledForActive() {
        Product product = service.save(command(null, null, ProductStatus.ACTIVE, Map.of(
                AUTHOR, List.of(ofText("Kowalski")),
                PAGES, List.of(ofNumber(BigDecimal.ZERO)),
                EBOOK, List.of(ofBool(false)))));

        assertThat(product.getStatus()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(storedCompleteness(product.getId())).isEqualTo("3/3");
    }

    @Test
    void blankTextIsNotFilled() {
        ProductCommand command = command(null, null, ProductStatus.ACTIVE, Map.of(
                AUTHOR, List.of(ofText("   ")),
                PAGES, List.of(ofNumber(BigDecimal.ONE)),
                EBOOK, List.of(ofBool(true))));

        assertThatThrownBy(() -> service.save(command))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors())
                        .containsEntry("attributes.AUTHOR", "REQUIRED_FOR_ACTIVE"));
    }

    @Test
    void draftBecomesActiveOnceCompleteAndVersionIsBumped() {
        Product draft = service.save(draft(Map.of(AUTHOR, List.of(ofText("Kowalski")))));
        Long draftVersion = draft.getVersion();

        Product active = service.save(command(draft.getId(), draftVersion, ProductStatus.ACTIVE, Map.of(
                AUTHOR, List.of(ofText("Kowalski")),
                PAGES, List.of(ofNumber(new BigDecimal("12.5"))),
                EBOOK, List.of(ofBool(true)))));

        assertThat(active.getStatus()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(active.getVersion()).isGreaterThan(draftVersion);
        assertThat(storedCompleteness(active.getId())).isEqualTo("3/3");
    }

    @Test
    void changingOnlyValuesBumpsVersionAndModificationDate() {
        Product product = service.save(draft(Map.of(AUTHOR, List.of(ofText("Kowalski")))));
        Long version = product.getVersion();
        Instant modifiedAt = product.getModifiedAt();

        Product changed = service.save(command(product.getId(), version, ProductStatus.DRAFT,
                Map.of(AUTHOR, List.of(ofText("Nowak")))));

        assertThat(changed.getVersion()).isGreaterThan(version);
        assertThat(changed.getModifiedAt()).isAfterOrEqualTo(modifiedAt);
        assertThat(jdbc.queryForObject(
                "SELECT value_text FROM product_attribute_value WHERE product_id = ? AND attribute_id = ?",
                String.class, product.getId(), AUTHOR)).isEqualTo("Nowak");
    }

    @Test
    void staleVersionIsRejected() {
        Product product = service.save(draft(Map.of(AUTHOR, List.of(ofText("Kowalski")))));
        Long staleVersion = product.getVersion();
        service.save(command(product.getId(), staleVersion, ProductStatus.DRAFT,
                Map.of(AUTHOR, List.of(ofText("Nowak")))));

        assertThatThrownBy(() -> service.save(command(product.getId(), staleVersion, ProductStatus.DRAFT,
                Map.of(AUTHOR, List.of(ofText("Wiśniewska"))))))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void invalidValuesAreRejectedPerField() {
        ProductCommand command = draft(Map.of(
                ORPHAN, List.of(ofText("x")),
                AUTHOR, List.of(ofText("Kowalski"), ofText("Nowak")),
                PAGES, List.of(ofNumber(new BigDecimal("1.23456"))),
                EBOOK, List.of(ofText("tak"))));

        assertThatThrownBy(() -> service.save(command))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors()).containsOnly(
                        Map.entry("attributes." + ORPHAN, "ATTRIBUTE_NOT_IN_CATEGORY"),
                        Map.entry("attributes.AUTHOR", "SINGLE_VALUE"),
                        Map.entry("attributes.PAGES", "TOO_MANY_DECIMALS"),
                        Map.entry("attributes.EBOOK", "WRONG_TYPE")));
    }

    // --- US3: dziedziczenie, zaostrzanie, tylko liść ---

    @Autowired
    EffectiveAttributeRepository effectiveAttributes;

    @Test
    void leafInheritsAttributesFromAncestors() {
        assertThat(effectiveAttributes.forCategory(LEAF))
                .extracting(a -> a.code() + ":" + a.required())
                .containsExactly("AUTHOR:true", "EBOOK:true", "PAGES:true", "SUBTITLE:false", "SERIES:false");
    }

    @Test
    void tighteningMakesAttributeRequiredOnlyInSubtree() {
        assertThat(effectiveAttributes.forCategory(900003))
                .extracting(a -> a.code() + ":" + a.required())
                .containsExactly("AUTHOR:true", "SERIES:true");
        assertThat(effectiveAttributes.forCategory(LEAF))
                .filteredOn(a -> a.code().equals("SERIES"))
                .singleElement()
                .satisfies(a -> assertThat(a.required()).isFalse());
    }

    @Test
    void productCannotBePlacedInCategoryWithSubcategories() {
        ProductCommand command = new ProductCommand(null, null, EAN, "Książka", ROOT, ProductStatus.DRAFT,
                Map.of(AUTHOR, List.of(ofText("Kowalski"))));

        assertThatThrownBy(() -> service.save(command))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors())
                        .containsEntry("categoryId", "NOT_LEAF"));
    }

    // --- US5: EAN-13 ---

    @Test
    void eanWithWrongCheckDigitIsRejected() {
        ProductCommand command = new ProductCommand(null, null, "5901234123458", "Książka", LEAF,
                ProductStatus.DRAFT, Map.of());

        assertThatThrownBy(() -> service.save(command))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors())
                        .containsEntry("ean", "INVALID"));
    }

    @Test
    void eanUsedByAnotherProductIsRejected() {
        service.save(draft(Map.of()));

        assertThatThrownBy(() -> service.save(draft(Map.of())))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).errors())
                        .containsExactly(Map.entry("ean", "DUPLICATE")));
    }

    @Test
    void leadingZeroOfEanIsPreserved() {
        Product product = service.save(new ProductCommand(null, null, "0012345678905", "Książka", LEAF,
                ProductStatus.DRAFT, Map.of()));
        em.flush();
        em.clear();

        assertThat(em.find(Product.class, product.getId()).getEan()).isEqualTo("0012345678905");
    }

    static final String EAN = "5901234123457";

    private ProductCommand draft(Map<Long, List<AttributeValue>> values) {
        return command(null, null, ProductStatus.DRAFT, values);
    }

    private ProductCommand command(Long id, Long version, ProductStatus status, Map<Long, List<AttributeValue>> values) {
        return new ProductCommand(id, version, EAN, "Książka testowa", LEAF, status, values);
    }

    private String storedCompleteness(long productId) {
        em.flush();
        return jdbc.queryForObject("SELECT required_filled || '/' || required_total FROM product WHERE id = ?",
                String.class, productId);
    }
}
