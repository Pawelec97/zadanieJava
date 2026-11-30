package com.pawelec97.catalog.product.service;

import com.pawelec97.catalog.attribute.repository.AttributeRepository;
import com.pawelec97.catalog.category.domain.Category;
import com.pawelec97.catalog.category.repository.CategoryRepository;
import com.pawelec97.catalog.category.repository.EffectiveAttributeDefinition;
import com.pawelec97.catalog.category.repository.EffectiveAttributeRepository;
import com.pawelec97.catalog.common.NotFoundException;
import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.dictionary.repository.DictionaryValueRepository;
import com.pawelec97.catalog.product.domain.AttributeValue;
import com.pawelec97.catalog.product.domain.AttributeValueRules;
import com.pawelec97.catalog.product.domain.AttributeValueRules.Completeness;
import com.pawelec97.catalog.product.domain.Product;
import com.pawelec97.catalog.product.domain.ProductAttributeValue;
import com.pawelec97.catalog.product.repository.ProductAttributeValueRepository;
import com.pawelec97.catalog.product.repository.ProductDetails;
import com.pawelec97.catalog.product.repository.ProductDetailsRepository;
import com.pawelec97.catalog.product.repository.ProductListCriteria;
import com.pawelec97.catalog.product.repository.ProductListRepository;
import com.pawelec97.catalog.product.repository.ProductPage;
import com.pawelec97.catalog.product.repository.ProductRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Jedyna ścieżka zapisu produktu (FR-016): walidacja domenowa, wartości, kompletność, data
 * modyfikacji i wersja — w jednej transakcji. Korzystają z niej formularz (003) i zmiana masowa (004).
 */
@Service
public class ProductServiceImpl implements ProductService {

    private static final String EAN_UNIQUE_CONSTRAINT = "product_ean_key";

    private final ProductRepository products;
    private final ProductAttributeValueRepository productValues;
    private final ProductDetailsRepository details;
    private final ProductListRepository list;
    private final CategoryRepository categories;
    private final AttributeRepository attributes;
    private final DictionaryValueRepository dictionaryValues;
    private final EffectiveAttributeRepository effectiveAttributes;
    private final Clock clock = Clock.systemUTC();

    public ProductServiceImpl(ProductRepository products, ProductAttributeValueRepository productValues,
                              ProductDetailsRepository details, ProductListRepository list,
                              CategoryRepository categories, AttributeRepository attributes,
                              DictionaryValueRepository dictionaryValues, EffectiveAttributeRepository effectiveAttributes) {
        this.products = products;
        this.productValues = productValues;
        this.details = details;
        this.list = list;
        this.categories = categories;
        this.attributes = attributes;
        this.dictionaryValues = dictionaryValues;
        this.effectiveAttributes = effectiveAttributes;
    }

    @Override
    public Optional<ProductDetails> findDetails(long id) {
        return details.findById(id);
    }

    @Override
    public ProductPage findPage(ProductListCriteria criteria) {
        return list.findPage(criteria);
    }

    @Override
    @Transactional
    public Product save(ProductCommand command) {
        Product existing = command.id() == null ? null : products.findById(command.id())
                .orElseThrow(() -> new NotFoundException("Product not found"));
        if (command.categoryId() == null) {
            throw ValidationException.of("categoryId", "REQUIRED");
        }
        Category category = categories.findById(command.categoryId())
                .orElseThrow(() -> ValidationException.of("categoryId", "NOT_FOUND"));

        List<EffectiveAttributeDefinition> effective = effectiveAttributes.forCategory(category.getId());
        Map<Long, List<AttributeValue>> values = ProductValidator.validate(
                command, category.isLeaf(), effective, dictionaryValues.dictionaryIdsOf(dictValueIds(command.values())));
        if (eanTakenByAnotherProduct(command)) {
            throw ValidationException.of("ean", "DUPLICATE");
        }
        Completeness completeness = AttributeValueRules.completeness(ProductValidator.toRules(effective), values);
        try {
            return write(existing, command, category, completeness, values, clock.instant());
        } catch (DataIntegrityViolationException e) {
            // Wyścig: dwa zapisy z tym samym EAN-em przeszły sprawdzenie wyżej naraz — rozstrzyga UNIQUE.
            if (violates(e, EAN_UNIQUE_CONSTRAINT)) {
                throw ValidationException.of("ean", "DUPLICATE");
            }
            throw e;
        }
    }

    private Product write(Product existing, ProductCommand command, Category category, Completeness completeness,
                          Map<Long, List<AttributeValue>> values, Instant now) {
        Product product;
        if (existing == null) {
            product = products.save(
                    new Product(command.ean(), command.name(), category, command.status(), completeness, now));
        } else {
            product = existing;
            // Wersja z formularza ≠ bieżąca → ktoś zapisał w międzyczasie. Wyścig dwóch zapisów
            // w tej samej chwili łapie @Version przy UPDATE ... WHERE version = ?.
            if (!Objects.equals(command.version(), product.getVersion())) {
                throw new ObjectOptimisticLockingFailureException(Product.class, product.getId());
            }
            product.update(command.ean(), command.name(), category, command.status(), completeness, now);
            productValues.deleteByProduct(product);
        }

        // Wartości jednego produktu (kilkanaście wierszy); INSERT-y batchowane przez Hibernate
        // (hibernate.jdbc.batch_size), referencje do atrybutów i słownika bez SELECT-ów.
        List<ProductAttributeValue> rows = new ArrayList<>();
        values.forEach((attributeId, attributeValues) -> {
            for (AttributeValue value : attributeValues) {
                rows.add(new ProductAttributeValue(product, attributes.getReferenceById(attributeId), value,
                        value.dictValueId() == null ? null : dictionaryValues.getReferenceById(value.dictValueId())));
            }
        });
        productValues.saveAll(rows);
        products.flush();
        return product;
    }

    /** Czytelny błąd pola zamiast wyjątku z bazy w typowym przypadku; UNIQUE zostaje ostatnią linią. */
    private boolean eanTakenByAnotherProduct(ProductCommand command) {
        return command.id() == null
                ? products.existsByEan(command.ean())
                : products.existsByEanAndIdNot(command.ean(), command.id());
    }

    private static boolean violates(Throwable e, String constraint) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConstraintViolationException cve && constraint.equals(cve.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    /** Id wartości słownikowych z żądania — ich słowniki sprawdzi walidator. */
    private static Set<Long> dictValueIds(Map<Long, List<AttributeValue>> values) {
        if (values == null) {
            return Set.of();
        }
        return values.values().stream()
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter(v -> v != null && v.dictValueId() != null)
                .map(AttributeValue::dictValueId)
                .collect(Collectors.toSet());
    }
}
