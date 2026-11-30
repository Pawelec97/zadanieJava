package com.pawelec97.catalog.attribute.repository;

import com.pawelec97.catalog.attribute.Attribute;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttributeRepository extends JpaRepository<Attribute, Long> {
}
