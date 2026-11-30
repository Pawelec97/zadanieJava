package com.pawelec97.catalog.product.repository;

import com.pawelec97.catalog.product.domain.Product;
import org.springframework.data.jpa.repository.JpaRepository;

/** Zapis produktu (JPA, {@code @Version}); odczyty do API idą przez repozytoria JDBC. */
public interface ProductRepository extends JpaRepository<Product, Long> {

    boolean existsByEan(String ean);

    boolean existsByEanAndIdNot(String ean, Long id);
}
