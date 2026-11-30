package com.pawelec97.catalog.product.repository;

import com.pawelec97.catalog.product.domain.Product;
import com.pawelec97.catalog.product.domain.ProductAttributeValue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ProductAttributeValueRepository extends JpaRepository<ProductAttributeValue, Long> {

    /** Jednym {@code DELETE}, bez wczytywania wierszy — zapis produktu wstawia potem pełny zestaw wartości. */
    @Modifying
    @Query("DELETE FROM ProductAttributeValue v WHERE v.product = :product")
    void deleteByProduct(Product product);
}
