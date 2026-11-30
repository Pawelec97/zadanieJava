package com.pawelec97.catalog.dictionary.repository;

import java.util.List;
import java.util.Optional;

/**
 * Zapytania słownika pisane w SQL (wyszukiwanie {@code LIKE}, {@code INSERT … ON CONFLICT}) — część
 * {@link DictionaryValueRepository}; implementacja w {@link DictionaryValueQueriesImpl}.
 */
public interface DictionaryValueQueries {

    /**
     * Wartości, których postać znormalizowana zawiera frazę; najpierw te, które się od niej zaczynają.
     *
     * @param normalizedPhrase fraza po {@link com.pawelec97.catalog.dictionary.domain.DictionaryNormalizer}
     */
    List<DictionaryValueOption> suggest(long dictionaryId, String normalizedPhrase, int limit);

    Optional<DictionaryValueOption> findInDictionary(long dictionaryId, long valueId);

    /** Wstawia wartość, chyba że równa po normalizacji już jest w słowniku; zwraca id nowej albo pusto. */
    Optional<Long> insertIfAbsent(long dictionaryId, String value, String normalizedValue);

    DictionaryValueOption getByNormalizedValue(long dictionaryId, String normalizedValue);
}
