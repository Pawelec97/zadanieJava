package com.pawelec97.catalog.attribute.domain;

import com.pawelec97.catalog.dictionary.domain.Dictionary;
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

/** Definicja cechy produktu; atrybut słownikowy wskazuje (współdzielony) słownik. */
@Entity
public class Attribute {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "attribute_seq")
    @SequenceGenerator(name = "attribute_seq", sequenceName = "attribute_seq", allocationSize = 50)
    private Long id;

    private String code;

    private String name;

    @Enumerated(EnumType.STRING)
    private AttributeType type;

    private boolean multiValue;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dictionary_id")
    private Dictionary dictionary;

    protected Attribute() {
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public AttributeType getType() {
        return type;
    }

    public boolean isMultiValue() {
        return multiValue;
    }

    public Dictionary getDictionary() {
        return dictionary;
    }
}
