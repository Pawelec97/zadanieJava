package com.pawelec97.catalog.attribute.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;

/**
 * Przypisanie atrybutu do kategorii; obowiązuje kategorię i całe jej poddrzewo.
 * Ten sam atrybut niżej w drzewie może tylko zaostrzyć wymaganie (FR-005a).
 */
@Entity
public class CategoryAttribute {

    @EmbeddedId
    private Id id;

    private boolean required;

    protected CategoryAttribute() {
    }

    public Id getId() {
        return id;
    }

    public boolean isRequired() {
        return required;
    }

    @Embeddable
    public record Id(
            @Column(name = "category_id") Long categoryId,
            @Column(name = "attribute_id") Long attributeId) {
    }
}
