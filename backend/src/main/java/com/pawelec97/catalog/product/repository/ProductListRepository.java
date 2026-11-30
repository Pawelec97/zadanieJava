package com.pawelec97.catalog.product.repository;

public interface ProductListRepository {

    ProductPage findPage(ProductListCriteria criteria);
}
