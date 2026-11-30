package com.pawelec97.catalog.product.domain;

import com.pawelec97.catalog.attribute.domain.Attribute;
import com.pawelec97.catalog.dictionary.domain.DictionaryValue;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import java.math.BigDecimal;

/**
 * Pojedyncza wartość atrybutu produktu (EAV z typowanymi kolumnami).
 * Dokładnie jedna z kolumn wartości jest niepusta (CHECK w bazie); atrybut wielowartościowy = wiele wierszy.
 */
@Entity
public class ProductAttributeValue {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "product_attribute_value_seq")
    @SequenceGenerator(name = "product_attribute_value_seq", sequenceName = "product_attribute_value_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attribute_id")
    private Attribute attribute;

    private String valueText;

    private BigDecimal valueNum;

    private Boolean valueBool;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dict_value_id")
    private DictionaryValue dictValue;

    protected ProductAttributeValue() {
    }

    public ProductAttributeValue(Product product, Attribute attribute, AttributeValue value, DictionaryValue dictValue) {
        this.product = product;
        this.attribute = attribute;
        this.valueText = value.text();
        this.valueNum = value.number();
        this.valueBool = value.bool();
        this.dictValue = dictValue;
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public Attribute getAttribute() {
        return attribute;
    }

    public String getValueText() {
        return valueText;
    }

    public BigDecimal getValueNum() {
        return valueNum;
    }

    public Boolean getValueBool() {
        return valueBool;
    }

    public DictionaryValue getDictValue() {
        return dictValue;
    }
}
