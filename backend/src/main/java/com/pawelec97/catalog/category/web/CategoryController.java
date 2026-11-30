package com.pawelec97.catalog.category.web;

import com.pawelec97.catalog.category.service.CategoryService;
import com.pawelec97.catalog.category.web.dto.AttributeFieldResponse;
import com.pawelec97.catalog.category.web.dto.CategoryResponse;
import com.pawelec97.catalog.category.web.mapper.CategoryMapper;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CategoryController {

    private final CategoryService service;
    private final CategoryMapper mapper;

    public CategoryController(CategoryService service, CategoryMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    /**
     * {@code GET /api/categories} — wszystkie kategorie (~500) z pełną ścieżką do filtra listy i wyboru
     * kategorii w formularzu. Jedno zapytanie; drzewo się nie zmienia (brak edycji).
     */
    @GetMapping("/api/categories")
    List<CategoryResponse> categories() {
        return mapper.toCategoryResponses(service.findAll());
    }

    /**
     * {@code GET /api/categories/{id}/attributes} — pola formularza: efektywne atrybuty kategorii (003, R4),
     * pogrupowane wg kategorii pochodzenia od korzenia; w grupie najpierw wymagane, potem po nazwie.
     */
    @GetMapping("/api/categories/{id}/attributes")
    List<AttributeFieldResponse> attributes(@PathVariable long id) {
        return mapper.toFieldResponses(service.findAttributeFields(id));
    }
}
