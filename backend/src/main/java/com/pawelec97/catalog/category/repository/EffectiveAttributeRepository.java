package com.pawelec97.catalog.category.repository;

import java.util.List;
import java.util.Map;

/** Atrybuty obowiązujące w kategorii razem z odziedziczonymi po przodkach. */
public interface EffectiveAttributeRepository {

    /** Najpierw wymagane, potem opcjonalne, w grupach po nazwie — kolejność pól formularza (003). */
    List<EffectiveAttributeDefinition> forCategory(long categoryId);

    /** attributeId → kategoria, w której atrybut przypisano najwyżej na ścieżce. */
    Map<Long, AttributeOrigin> originsForCategory(long categoryId);
}
