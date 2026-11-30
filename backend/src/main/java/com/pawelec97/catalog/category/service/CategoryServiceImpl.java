package com.pawelec97.catalog.category.service;

import com.pawelec97.catalog.category.domain.Category;
import com.pawelec97.catalog.category.repository.AttributeOrigin;
import com.pawelec97.catalog.category.repository.CategoryRepository;
import com.pawelec97.catalog.category.repository.EffectiveAttributeRepository;
import com.pawelec97.catalog.common.NotFoundException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categories;
    private final EffectiveAttributeRepository effectiveAttributes;

    public CategoryServiceImpl(CategoryRepository categories, EffectiveAttributeRepository effectiveAttributes) {
        this.categories = categories;
        this.effectiveAttributes = effectiveAttributes;
    }

    @Override
    public List<Category> findAll() {
        return categories.findAllByOrderByFullNamePathAscIdAsc();
    }

    @Override
    public List<AttributeField> findAttributeFields(long categoryId) {
        if (!categories.existsById(categoryId)) {
            throw new NotFoundException("Category not found");
        }
        Map<Long, AttributeOrigin> origins = effectiveAttributes.originsForCategory(categoryId);
        return effectiveAttributes.forCategory(categoryId).stream()
                .map(d -> AttributeField.of(d, origins.get(d.attributeId())))
                .sorted(Comparator.comparingInt(AttributeField::originLevel))   // stabilne: zachowuje kolejność w grupie
                .toList();
    }
}
