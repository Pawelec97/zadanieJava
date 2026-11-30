package com.pawelec97.catalog.product.domain;

import com.pawelec97.catalog.category.domain.Category;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Version;
import java.time.Instant;

/**
 * Produkt. Kompletność ({@code requiredFilled}/{@code requiredTotal}), {@code modifiedAt}
 * i {@code version} są aktualizowane przy każdej zmianie wartości atrybutów (konstytucja I).
 * Wartości atrybutów nie są mapowane jako kolekcja — zapis idzie przez serwis, bez N+1.
 */
@Entity
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "product_seq")
    @SequenceGenerator(name = "product_seq", sequenceName = "product_seq", allocationSize = 50)
    private Long id;

    private String ean;

    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @Enumerated(EnumType.STRING)
    private ProductStatus status;

    @Version
    private Long version;

    private Instant modifiedAt;

    private int requiredFilled;

    private int requiredTotal;

    protected Product() {
    }

    public Product(String ean, String name, Category category, ProductStatus status,
            AttributeValueRules.Completeness completeness, Instant now) {
        update(ean, name, category, status, completeness, now);
    }

    /**
     * Każdy zapis ustawia {@code modifiedAt}, więc wiersz jest zawsze „brudny” i Hibernate
     * podbija {@code version} — także gdy zmieniły się tylko wartości atrybutów (FR-018).
     */
    public void update(String ean, String name, Category category, ProductStatus status,
                AttributeValueRules.Completeness completeness, Instant now) {
        this.ean = ean;
        this.name = name;
        this.category = category;
        this.status = status;
        this.requiredFilled = completeness.filled();
        this.requiredTotal = completeness.total();
        this.modifiedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getEan() {
        return ean;
    }

    public String getName() {
        return name;
    }

    public Category getCategory() {
        return category;
    }

    public ProductStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getModifiedAt() {
        return modifiedAt;
    }

    public int getRequiredFilled() {
        return requiredFilled;
    }

    public int getRequiredTotal() {
        return requiredTotal;
    }
}
