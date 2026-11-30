package com.pawelec97.catalog.dictionary.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;

/**
 * Pozycja słownika: {@code value} do wyświetlania (postać z pierwszego dodania),
 * {@code normalizedValue} unikalna w obrębie słownika (FR-007, FR-008).
 */
@Entity
public class DictionaryValue {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "dictionary_value_seq")
    @SequenceGenerator(name = "dictionary_value_seq", sequenceName = "dictionary_value_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dictionary_id")
    private Dictionary dictionary;

    private String value;

    private String normalizedValue;

    protected DictionaryValue() {
    }

    public Long getId() {
        return id;
    }

    public Dictionary getDictionary() {
        return dictionary;
    }

    public String getValue() {
        return value;
    }

    public String getNormalizedValue() {
        return normalizedValue;
    }
}
