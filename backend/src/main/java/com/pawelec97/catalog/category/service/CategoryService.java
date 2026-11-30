package com.pawelec97.catalog.category.service;

import com.pawelec97.catalog.category.domain.Category;
import java.util.List;

/** Drzewo kategorii (tylko odczyt — brak edycji) i pola formularza produktu dla kategorii. */
public interface CategoryService {

    List<Category> findAll();

    /**
     * Efektywne atrybuty kategorii pogrupowane według kategorii pochodzenia od korzenia; w grupie najpierw
     * wymagane, potem po nazwie.
     *
     * @throws com.pawelec97.catalog.common.NotFoundException kategoria nie istnieje
     */
    List<AttributeField> findAttributeFields(long categoryId);
}
