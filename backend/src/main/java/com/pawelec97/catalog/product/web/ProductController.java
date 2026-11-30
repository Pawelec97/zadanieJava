package com.pawelec97.catalog.product.web;

import com.pawelec97.catalog.common.NotFoundException;
import com.pawelec97.catalog.product.domain.Product;
import com.pawelec97.catalog.product.service.ProductService;
import com.pawelec97.catalog.product.web.dto.ProductDetailsResponse;
import com.pawelec97.catalog.product.web.dto.ProductSaveRequest;
import com.pawelec97.catalog.product.web.mapper.ProductMapper;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Formularz produktu (003, contracts/api.md). Zapis wyłącznie przez {@link ProductService#save} — ta sama
 * walidacja i transakcja co każda inna ścieżka zmiany produktu (konstytucja I). Kontroler tylko tłumaczy JSON.
 */
@RestController
public class ProductController {

    private final ProductService service;
    private final ProductMapper mapper;

    public ProductController(ProductService service, ProductMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @GetMapping("/api/products/{id}")
    ProductDetailsResponse get(@PathVariable long id) {
        return service.findDetails(id)
                .map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("Product not found"));
    }

    @PostMapping("/api/products")
    ResponseEntity<ProductDetailsResponse> create(@RequestBody ProductSaveRequest request) {
        Product saved = service.save(mapper.toCommand(null, request));
        return ResponseEntity.created(URI.create("/api/products/" + saved.getId())).body(get(saved.getId()));
    }

    /** {@code version} z treści (D1): wersja odczytana przy otwarciu formularza; inna niż bieżąca → 409. */
    @PutMapping("/api/products/{id}")
    ProductDetailsResponse update(@PathVariable long id, @RequestBody ProductSaveRequest request) {
        service.save(mapper.toCommand(id, request));
        return get(id);
    }
}
