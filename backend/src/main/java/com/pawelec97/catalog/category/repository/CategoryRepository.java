package com.pawelec97.catalog.category.repository;

import com.pawelec97.catalog.category.domain.Category;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    /** Wszystkie kategorie (~500) w kolejności pełnych ścieżek — do filtra listy i wyboru kategorii w formularzu. */
    List<Category> findAllByOrderByFullNamePathAscIdAsc();
}
