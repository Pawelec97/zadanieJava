package com.pawelec97.catalog.dictionary.domain;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Postać znormalizowana wartości słownika — klucz unikalności (FR-007, research R7).
 * NFC → zwinięcie białych znaków (także U+00A0) → trim → lower. Diakrytyki zostają: „Łódź” ≠ „Lodz”.
 */
public final class DictionaryNormalizer {

    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\p{Z}]+");

    private DictionaryNormalizer() {
    }

    public static String normalize(String raw) {
        String nfc = Normalizer.normalize(raw, Normalizer.Form.NFC);
        return WHITESPACE.matcher(nfc).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
    }
}
