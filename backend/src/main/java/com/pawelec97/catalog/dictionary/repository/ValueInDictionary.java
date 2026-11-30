package com.pawelec97.catalog.dictionary.repository;

/** Do którego słownika należy wartość — potrzebne do sprawdzenia, czy wartość pasuje do atrybutu. */
public record ValueInDictionary(long valueId, long dictionaryId) {
}
