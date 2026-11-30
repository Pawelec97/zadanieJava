package com.pawelec97.catalog.category.repository;

import com.pawelec97.catalog.category.Category;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {
}
