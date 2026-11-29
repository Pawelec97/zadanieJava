package com.pawelec97.catalog.product;

import com.pawelec97.catalog.attribute.Attribute;
import com.pawelec97.catalog.category.Category;
import com.pawelec97.catalog.category.EffectiveAttributesQuery;
import com.pawelec97.catalog.category.EffectiveAttributesQuery.EffectiveAttributeDefinition;
import com.pawelec97.catalog.dictionary.DictionaryValue;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import java.sql.Array;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Jedyna ścieżka zapisu produktu (FR-016): walidacja domenowa, wartości, kompletność, data
 * modyfikacji i wersja — w jednej transakcji. Z tej samej metody skorzystają formularz (003)
 * i zmiana masowa (004).
 */
@Service
public class ProductService {

    private final EntityManager em;
    private final JdbcTemplate jdbc;
    private final EffectiveAttributesQuery effectiveAttributes;
    private final Clock clock;

    public ProductService(EntityManager em, JdbcTemplate jdbc, EffectiveAttributesQuery effectiveAttributes) {
        this.em = em;
        this.jdbc = jdbc;
        this.effectiveAttributes = effectiveAttributes;
        this.clock = Clock.systemUTC();
    }

    @Transactional
    public Product save(ProductCommand command) {
        Category category = em.find(Category.class, command.categoryId());
        if (category == null) {
            throw new ProductValidationException(Map.of("categoryId", "NOT_FOUND"));
        }
        List<EffectiveAttributeDefinition> effective = effectiveAttributes.forCategory(category.getId());
        Map<Long, List<AttributeValue>> values = ProductValidator.validate(
                command, category.isLeaf(), effective, dictionariesOf(command.values()));
        if (eanTakenByAnotherProduct(command)) {
            throw new ProductValidationException(Map.of("ean", "DUPLICATE"));
        }
        AttributeValueRules.Completeness completeness =
                AttributeValueRules.completeness(ProductValidator.toRules(effective), values);
        Instant now = clock.instant();
        try {
            return write(command, category, completeness, values, now);
        } catch (PersistenceException e) {
            // Wyścig: dwa zapisy z tym samym EAN-em przeszły sprawdzenie wyżej naraz — rozstrzyga UNIQUE.
            if (violates(e, EAN_UNIQUE_CONSTRAINT)) {
                throw new ProductValidationException(Map.of("ean", "DUPLICATE"));
            }
            throw e;
        }
    }

    private Product write(ProductCommand command, Category category, AttributeValueRules.Completeness completeness,
                          Map<Long, List<AttributeValue>> values, Instant now) {
        Product product;
        if (command.id() == null) {
            product = new Product(command.ean(), command.name(), category, command.status(), completeness, now);
            em.persist(product);
        } else {
            product = em.find(Product.class, command.id());
            if (product == null) {
                throw new ProductValidationException(Map.of("id", "NOT_FOUND"));
            }
            // Wersja z formularza ≠ bieżąca → ktoś zapisał w międzyczasie. Wyścig dwóch zapisów
            // w tej samej chwili łapie @Version przy UPDATE ... WHERE version = ?.
            if (!Objects.equals(command.version(), product.getVersion())) {
                throw new ObjectOptimisticLockingFailureException(Product.class, product.getId());
            }
            product.update(command.ean(), command.name(), category, command.status(), completeness, now);
            em.createQuery("DELETE FROM ProductAttributeValue v WHERE v.product = :product")
                    .setParameter("product", product)
                    .executeUpdate();
        }

        // Wstawienia batchowane przez Hibernate (hibernate.jdbc.batch_size) — bez N+1; referencje bez SELECT-ów.
        values.forEach((attributeId, attributeValues) -> {
            Attribute attribute = em.getReference(Attribute.class, attributeId);
            for (AttributeValue value : attributeValues) {
                DictionaryValue dictValue = value.dictValueId() == null
                        ? null
                        : em.getReference(DictionaryValue.class, value.dictValueId());
                em.persist(new ProductAttributeValue(product, attribute, value, dictValue));
            }
        });
        em.flush();
        return product;
    }

    private static final String EAN_UNIQUE_CONSTRAINT = "product_ean_key";

    private static boolean violates(Throwable e, String constraint) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConstraintViolationException cve && constraint.equals(cve.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    /** Czytelny błąd pola zamiast wyjątku z bazy w typowym przypadku; UNIQUE zostaje ostatnią linią. */
    private boolean eanTakenByAnotherProduct(ProductCommand command) {
        Boolean taken = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM product WHERE ean = ? AND id IS DISTINCT FROM CAST(? AS bigint))",
                Boolean.class, command.ean(), command.id());
        return Boolean.TRUE.equals(taken);
    }

    /** dictValueId → dictionaryId dla wszystkich wartości słownikowych z żądania, jednym zapytaniem. */
    private Map<Long, Long> dictionariesOf(Map<Long, List<AttributeValue>> values) {
        if (values == null) {
            return Map.of();
        }
        Long[] ids = values.values().stream()
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter(v -> v != null && v.dictValueId() != null)
                .map(AttributeValue::dictValueId)
                .distinct()
                .toArray(Long[]::new);
        if (ids.length == 0) {
            return Map.of();
        }
        Map<Long, Long> result = new HashMap<>();
        jdbc.query(connection -> {
            Array array = connection.createArrayOf("bigint", ids);
            var statement = connection.prepareStatement(
                    "SELECT id, dictionary_id FROM dictionary_value WHERE id = ANY (?)");
            statement.setArray(1, array);
            return statement;
        }, rs -> {
            result.put(rs.getLong("id"), rs.getLong("dictionary_id"));
        });
        return result;
    }
}
