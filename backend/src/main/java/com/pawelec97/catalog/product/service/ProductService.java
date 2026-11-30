package com.pawelec97.catalog.product.service;

import com.pawelec97.catalog.product.domain.Product;
import com.pawelec97.catalog.product.repository.ProductDetails;
import com.pawelec97.catalog.product.repository.ProductListCriteria;
import com.pawelec97.catalog.product.repository.ProductPage;
import java.util.Optional;

/** Produkty: odczyt do formularza, lista i zapis — jedyna ścieżka zmiany produktu (konstytucja I). */
public interface ProductService {

    Optional<ProductDetails> findDetails(long id);

    ProductPage findPage(ProductListCriteria criteria);

    /**
     * Zapis z formularza i ze zmiany masowej: walidacja, wartości atrybutów, kompletność, data modyfikacji i wersja
     * w jednej transakcji.
     *
     * @throws com.pawelec97.catalog.common.ValidationException błędy przy polach
     * @throws com.pawelec97.catalog.common.NotFoundException edycja nieistniejącego produktu
     * @throws org.springframework.orm.ObjectOptimisticLockingFailureException ktoś zapisał produkt w międzyczasie
     */
    Product save(ProductCommand command);
}
