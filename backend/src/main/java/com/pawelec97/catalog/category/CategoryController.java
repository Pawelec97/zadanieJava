package com.pawelec97.catalog.category;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.pawelec97.catalog.attribute.AttributeType;
import com.pawelec97.catalog.category.EffectiveAttributesQuery.AttributeOrigin;
import com.pawelec97.catalog.category.EffectiveAttributesQuery.EffectiveAttributeDefinition;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class CategoryController {

    private final JdbcTemplate jdbc;
    private final EffectiveAttributesQuery effectiveAttributes;

    public CategoryController(JdbcTemplate jdbc, EffectiveAttributesQuery effectiveAttributes) {
        this.jdbc = jdbc;
        this.effectiveAttributes = effectiveAttributes;
    }

    /**
     * {@code GET /api/categories} — wszystkie kategorie (~500) z pełną ścieżką do filtra listy i wyboru
     * kategorii w formularzu. Jedno zapytanie; drzewo się nie zmienia (brak edycji).
     */
    @GetMapping("/api/categories")
    List<CategoryOption> categories() {
        return jdbc.query("SELECT id, full_name_path, is_leaf FROM category ORDER BY full_name_path, id",
                (rs, i) -> new CategoryOption(rs.getLong("id"), rs.getString("full_name_path"), rs.getBoolean("is_leaf")));
    }

    /**
     * {@code GET /api/categories/{id}/attributes} — pola formularza: efektywne atrybuty kategorii (003, R4),
     * pogrupowane wg kategorii pochodzenia od korzenia; w grupie najpierw wymagane, potem po nazwie.
     */
    @GetMapping("/api/categories/{id}/attributes")
    List<AttributeField> attributes(@PathVariable long id) {
        Boolean exists = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM category WHERE id = ?)", Boolean.class, id);
        if (!Boolean.TRUE.equals(exists)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found");
        }
        Map<Long, AttributeOrigin> origins = effectiveAttributes.originsForCategory(id);
        return effectiveAttributes.forCategory(id).stream()
                .map(d -> AttributeField.of(d, origins.get(d.attributeId())))
                .sorted(Comparator.comparingInt(AttributeField::originLevel))   // stabilne: zachowuje kolejność w grupie
                .toList();
    }

    record CategoryOption(long id, String fullNamePath, boolean leaf) {
    }

    record AttributeField(long attributeId, String code, String name, AttributeType type,
                          boolean multiValue, boolean required, Long dictionaryId,
                          long originCategoryId, String originCategoryName, @JsonIgnore int originLevel) {

        static AttributeField of(EffectiveAttributeDefinition d, AttributeOrigin origin) {
            return new AttributeField(d.attributeId(), d.code(), d.name(), d.type(), d.multiValue(), d.required(),
                    d.dictionaryId(), origin.categoryId(), origin.categoryName(), origin.level());
        }
    }
}
