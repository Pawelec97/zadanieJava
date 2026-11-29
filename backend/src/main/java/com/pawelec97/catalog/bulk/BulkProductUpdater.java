package com.pawelec97.catalog.bulk;

import com.pawelec97.catalog.category.EffectiveAttributesQuery;
import com.pawelec97.catalog.category.EffectiveAttributesQuery.EffectiveAttributeDefinition;
import com.pawelec97.catalog.product.AttributeValue;
import com.pawelec97.catalog.product.ProductCommand;
import com.pawelec97.catalog.product.ProductDetailsQuery;
import com.pawelec97.catalog.product.ProductDetailsQuery.AttributeValues;
import com.pawelec97.catalog.product.ProductDetailsQuery.ProductDetails;
import com.pawelec97.catalog.product.ProductDetailsQuery.ValueJson;
import com.pawelec97.catalog.product.ProductService;
import com.pawelec97.catalog.product.ProductValidationException;
import jakarta.persistence.OptimisticLockException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Zmiana masowa jednego produktu (research R4, decyzja „Zapis w jobie bulk”). Wartość stosowana do aktualnego stanu
 * produktu (Clarifications Q1) i zapisywana przez {@link ProductService#save} — ta sama walidacja i transakcja co
 * formularz (konstytucja I); każdy produkt we własnej krótkiej transakcji, więc odrzucenie jednego nie cofa innych
 * (częściowy sukces, decyzja 9). Własnych reguł produktu tu nie ma — tylko tłumaczenie wyniku na powód w raporcie.
 */
@Component
class BulkProductUpdater {

    private static final Logger log = LoggerFactory.getLogger(BulkProductUpdater.class);

    static final String ATTRIBUTE_NOT_IN_CATEGORY = "ATTRIBUTE_NOT_IN_CATEGORY";
    static final String CONCURRENT_MODIFICATION = "CONCURRENT_MODIFICATION";
    static final String UNEXPECTED = "UNEXPECTED";

    private final ProductDetailsQuery details;
    private final EffectiveAttributesQuery effectiveAttributes;
    private final ProductService products;
    private final TransactionTemplate newTransaction;

    BulkProductUpdater(ProductDetailsQuery details, EffectiveAttributesQuery effectiveAttributes,
                       ProductService products, PlatformTransactionManager transactionManager) {
        this.details = details;
        this.effectiveAttributes = effectiveAttributes;
        this.products = products;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Co ustawić: {@code value == null} — wyczyść wartość atrybutu. */
    record Change(long attributeId, AttributeValue value) {
    }

    enum Result { CHANGED, SKIPPED, FAILED }

    record Outcome(long productId, Result result, String reason) {
    }

    Outcome apply(long productId, Change change) {
        try {
            try {
                return newTransaction.execute(status -> applyOnce(productId, change, status));
            } catch (ObjectOptimisticLockingFailureException | OptimisticLockException e) {
                // Formularz zapisał produkt między naszym odczytem a zapisem — jedno ponowienie od świeżego odczytu.
                return newTransaction.execute(status -> applyOnce(productId, change, status));
            }
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException e) {
            return new Outcome(productId, Result.FAILED, CONCURRENT_MODIFICATION);
        } catch (RuntimeException e) {
            // Błąd jednego produktu nie przerywa operacji (FR-013).
            log.warn("Bulk update of product {} failed", productId, e);
            return new Outcome(productId, Result.FAILED, UNEXPECTED);
        }
    }

    private Outcome applyOnce(long productId, Change change, TransactionStatus status) {
        Optional<ProductDetails> found = details.find(productId);
        if (found.isEmpty()) {
            throw new IllegalStateException("Product " + productId + " from bulk snapshot not found");
        }
        ProductDetails product = found.get();

        // Dla „wyczyść” walidator nie ma czego odrzucić (brak wartości), więc przynależność sprawdzamy wprost —
        // tym samym zapytaniem efektywnych atrybutów, z którego korzysta zapis (research R4, FR-008).
        Optional<EffectiveAttributeDefinition> attribute = effectiveAttributes.forCategory(product.categoryId()).stream()
                .filter(a -> a.attributeId() == change.attributeId())
                .findFirst();
        if (attribute.isEmpty()) {
            return new Outcome(productId, Result.SKIPPED, ATTRIBUTE_NOT_IN_CATEGORY);
        }

        Map<Long, List<AttributeValue>> values = new LinkedHashMap<>();
        for (AttributeValues current : product.attributes()) {
            values.put(current.attributeId(), current.values().stream().map(ValueJson::toAttributeValue).toList());
        }
        // Zastąp (decyzja 11): ustawiana wartość zamiast wszystkich dotychczasowych; „wyczyść” — brak wartości.
        values.put(change.attributeId(), change.value() == null ? List.of() : List.of(change.value()));

        try {
            // Wersja odczytana przed chwilą: zapis z formularza w międzyczasie → konflikt, nie ciche nadpisanie (FR-012).
            products.save(new ProductCommand(product.id(), product.version(), product.ean(), product.name(),
                    product.categoryId(), product.status(), values));
            return new Outcome(productId, Result.CHANGED, null);
        } catch (ProductValidationException e) {
            // Odrzucenie przez walidację produktu = pominięcie z powodem (FR-007, FR-009); nic nie zapisujemy.
            status.setRollbackOnly();
            return new Outcome(productId, Result.SKIPPED, reasonOf(e, attribute.get()));
        }
    }

    /** Powód z błędu pola zmienianego atrybutu ({@code REQUIRED_FOR_ACTIVE}, …), inaczej pierwszy błąd produktu. */
    private static String reasonOf(ProductValidationException e, EffectiveAttributeDefinition attribute) {
        String own = e.fieldErrors().get("attributes." + attribute.code());
        return own != null ? own : e.fieldErrors().values().iterator().next();
    }
}
