package com.pawelec97.catalog.category.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;

/** Węzeł drzewa kategorii; drzewo powstaje w generatorze (brak edycji — poza zakresem). */
@Entity
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "category_seq")
    @SequenceGenerator(name = "category_seq", sequenceName = "category_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Category parent;

    private String name;

    /** Materialized path, np. {@code /1/5/23/}; poddrzewo = {@code path LIKE '/1/5/%'}. */
    private String path;

    /** Ścieżka do wyświetlania, np. {@code Książki > Literatura > Kryminał}. */
    private String fullNamePath;

    @Column(name = "is_leaf")
    private boolean leaf;

    protected Category() {
    }

    public Long getId() {
        return id;
    }

    public Category getParent() {
        return parent;
    }

    public String getName() {
        return name;
    }

    public String getPath() {
        return path;
    }

    public String getFullNamePath() {
        return fullNamePath;
    }

    public boolean isLeaf() {
        return leaf;
    }
}
