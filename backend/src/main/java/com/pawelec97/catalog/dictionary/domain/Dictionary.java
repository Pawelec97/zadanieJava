package com.pawelec97.catalog.dictionary.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;

/** Nazwana lista dozwolonych wartości, współdzielona przez atrybuty. */
@Entity
public class Dictionary {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "dictionary_seq")
    @SequenceGenerator(name = "dictionary_seq", sequenceName = "dictionary_seq", allocationSize = 50)
    private Long id;

    private String name;

    protected Dictionary() {
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
