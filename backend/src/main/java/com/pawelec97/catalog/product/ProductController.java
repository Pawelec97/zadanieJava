package com.pawelec97.catalog.product;

import com.pawelec97.catalog.product.ProductDetailsQuery.ProductDetails;
import com.pawelec97.catalog.product.ProductDetailsQuery.ValueJson;
import java.math.BigDecimal;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Formularz produktu (003, contracts/api.md). Zapis wyłącznie przez {@link ProductService#save} — ta sama
 * walidacja i transakcja co każda inna ścieżka zmiany produktu (konstytucja I). Kontroler tylko tłumaczy JSON.
 */
@RestController
public class ProductController {

    private final ProductService service;
    private final ProductDetailsQuery details;

    public ProductController(ProductService service, ProductDetailsQuery details) {
        this.service = service;
        this.details = details;
    }

    @GetMapping("/api/products/{id}")
    ProductDetails get(@PathVariable long id) {
        return details.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
    }

    @PostMapping("/api/products")
    ResponseEntity<ProductDetails> create(@RequestBody ProductSaveRequest request) {
        Product saved = service.save(request.toCommand(null, null));
        return ResponseEntity.created(URI.create("/api/products/" + saved.getId())).body(get(saved.getId()));
    }

    /** {@code version} z treści (D1): wersja odczytana przy otwarciu formularza; inna niż bieżąca → 409. */
    @PutMapping("/api/products/{id}")
    ProductDetails update(@PathVariable long id, @RequestBody ProductSaveRequest request) {
        if (details.find(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        }
        service.save(request.toCommand(id, request.version()));
        return get(id);
    }

    record ProductSaveRequest(Long version, String ean, String name, Long categoryId, ProductStatus status,
                              Map<Long, List<ValueJson>> attributes) {

        ProductCommand toCommand(Long id, Long version) {
            if (categoryId == null) {
                throw new ProductValidationException(Map.of("categoryId", "REQUIRED"));
            }
            Map<Long, List<AttributeValue>> values = new LinkedHashMap<>();
            Map<String, String> errors = new LinkedHashMap<>();
            (attributes == null ? Map.<Long, List<ValueJson>>of() : attributes).forEach((attributeId, list) -> {
                try {
                    values.put(attributeId, list == null ? List.of() : list.stream().map(ProductSaveRequest::toValue).toList());
                } catch (NumberFormatException e) {
                    errors.put("attributes." + attributeId, "WRONG_TYPE");
                }
            });
            if (!errors.isEmpty()) {
                throw new ProductValidationException(errors);
            }
            return new ProductCommand(id, version, ean, name, categoryId, status, values);
        }

        private static AttributeValue toValue(ValueJson v) {
            BigDecimal number = v.number() == null ? null : new BigDecimal(v.number().strip());
            return new AttributeValue(v.text(), number, v.bool(), v.dictValueId());
        }
    }
}
