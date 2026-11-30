package com.pawelec97.catalog.product.repository;

import java.util.Optional;

public interface ProductDetailsRepository {

    Optional<ProductDetails> findById(long id);
}
