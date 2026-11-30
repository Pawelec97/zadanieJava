package com.pawelec97.catalog.dictionary.service;

/** Pozycja słownika po dodaniu; {@code created == false} — taka wartość już była (równa po normalizacji). */
public record DictionaryValueRef(long id, String value, boolean created) {
}
