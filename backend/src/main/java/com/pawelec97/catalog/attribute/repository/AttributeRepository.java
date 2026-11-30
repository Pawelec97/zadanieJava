package com.pawelec97.catalog.attribute.repository;

import com.pawelec97.catalog.attribute.domain.Attribute;
import com.pawelec97.catalog.attribute.domain.AttributeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Atrybuty odczytywane razem ze słownikiem (jednym JOIN-em) — {@code dictionary.id} dostępne poza transakcją. */
public interface AttributeRepository extends JpaRepository<Attribute, Long> {

    @Override
    @EntityGraph(attributePaths = "dictionary")
    Optional<Attribute> findById(Long id);

    @EntityGraph(attributePaths = "dictionary")
    List<Attribute> findAllByOrderByNameAscIdAsc();

    @EntityGraph(attributePaths = "dictionary")
    List<Attribute> findByTypeOrderByNameAscIdAsc(AttributeType type);
}
