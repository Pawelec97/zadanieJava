package com.pawelec97.catalog.attribute.service;

import com.pawelec97.catalog.attribute.domain.Attribute;
import com.pawelec97.catalog.attribute.domain.AttributeType;
import com.pawelec97.catalog.dictionary.repository.DictionaryValueOption;
import com.pawelec97.catalog.dictionary.service.DictionaryValueRef;
import java.util.List;

/**
 * Definicje atrybutów i wartości ich słowników. Metody z {@code attributeId} dotyczą atrybutu słownikowego:
 * nieistniejący atrybut → {@link com.pawelec97.catalog.common.NotFoundException}, niesłownikowy →
 * {@link com.pawelec97.catalog.common.ValidationException} {@code NOT_DICTIONARY_ATTRIBUTE}.
 */
public interface AttributeService {

    /** Wszystkie atrybuty po nazwie; {@code type == null} — bez filtra. Kilkaset wierszy, bez stronicowania. */
    List<Attribute> findAll(AttributeType type);

    /** Podpowiedzi wartości słownika atrybutu: maks. {@code limit} (do 20), fraza co najmniej 2 znaki. */
    List<DictionaryValueOption> suggestValues(long attributeId, String phrase, int limit);

    /** @throws com.pawelec97.catalog.common.NotFoundException wartość spoza słownika atrybutu */
    DictionaryValueOption findValue(long attributeId, long valueId);

    /** Dodaje brakującą wartość do słownika atrybutu albo zwraca istniejącą, równą po normalizacji. */
    DictionaryValueRef addValue(long attributeId, String value);
}
