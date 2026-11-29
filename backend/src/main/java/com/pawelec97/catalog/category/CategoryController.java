package com.pawelec97.catalog.category;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /api/categories} — wszystkie kategorie (~500) z pełną ścieżką do filtra listy
 * (data-model.md 002 „Kategoria do filtra”). Jedno zapytanie; drzewo się nie zmienia (brak edycji).
 */
@RestController
public class CategoryController {

    private final JdbcTemplate jdbc;

    public CategoryController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/categories")
    List<CategoryOption> categories() {
        return jdbc.query("SELECT id, full_name_path, is_leaf FROM category ORDER BY full_name_path, id",
                (rs, i) -> new CategoryOption(rs.getLong("id"), rs.getString("full_name_path"), rs.getBoolean("is_leaf")));
    }

    record CategoryOption(long id, String fullNamePath, boolean leaf) {
    }
}
