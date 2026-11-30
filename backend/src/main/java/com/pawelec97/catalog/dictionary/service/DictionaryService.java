package com.pawelec97.catalog.dictionary.service;

import com.pawelec97.catalog.dictionary.repository.DictionaryValueOption;
import java.util.List;
import java.util.Optional;

/** Wartości słowników: podpowiedzi przy wpisywaniu i dodawanie brakującej wartości z formularza. */
public interface DictionaryService {

    /** Podpowiedzi do frazy wpisanej przez użytkownika (porównanie po normalizacji). */
    List<DictionaryValueOption> suggest(long dictionaryId, String phrase, int limit);

    Optional<DictionaryValueOption> findValue(long dictionaryId, long valueId);

    /**
     * Zwraca nową albo istniejącą (równą po normalizacji) pozycję słownika — także przy dwóch dodaniach
     * tej samej wartości w tej samej chwili.
     */
    DictionaryValueRef addValue(long dictionaryId, String rawValue);
}
