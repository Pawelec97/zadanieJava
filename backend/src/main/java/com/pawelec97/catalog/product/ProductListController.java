package com.pawelec97.catalog.product;

import com.pawelec97.catalog.product.ProductListQuery.ProductListResult;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/products} — contracts/api.md (002). Nieznane parametry są ignorowane. */
@RestController
public class ProductListController {

    private final ProductListQuery query;

    public ProductListController(ProductListQuery query) {
        this.query = query;
    }

    @GetMapping("/api/products")
    ProductListResult list(@RequestParam Map<String, String> params) {
        return query.find(ProductListCriteria.from(params));
    }
}
