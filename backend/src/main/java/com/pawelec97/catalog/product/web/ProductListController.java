package com.pawelec97.catalog.product.web;

import com.pawelec97.catalog.product.repository.ProductListCriteria;
import com.pawelec97.catalog.product.service.ProductService;
import com.pawelec97.catalog.product.web.dto.ProductPageResponse;
import com.pawelec97.catalog.product.web.mapper.ProductMapper;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/products} — contracts/api.md (002). Nieznane parametry są ignorowane. */
@RestController
public class ProductListController {

    private final ProductService service;
    private final ProductMapper mapper;

    public ProductListController(ProductService service, ProductMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @GetMapping("/api/products")
    ProductPageResponse list(@RequestParam Map<String, String> params) {
        return mapper.toResponse(service.findPage(ProductListCriteria.from(params)));
    }
}
