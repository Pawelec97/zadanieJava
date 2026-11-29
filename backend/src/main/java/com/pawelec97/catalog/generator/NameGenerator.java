package com.pawelec97.catalog.generator;

import java.util.Random;

/** Losowe, wymawialne nazwy bez sensu biznesowego (zadanie: „dane bez sensu, realistyczny rozkład”). */
final class NameGenerator {

    private static final String[] SYLLABLES = {
            "ka", "ro", "mi", "le", "to", "sa", "ne", "po", "zu", "wi", "da", "re", "lo", "ma", "ti",
            "bo", "ge", "fa", "ny", "ło", "ść", "ża", "ki", "ra", "ve", "on", "ar", "el", "us", "an"};

    private final Random random;

    NameGenerator(Random random) {
        this.random = random;
    }

    /** Słowo z 2–4 sylab, z wielkiej litery. */
    String word() {
        int syllables = 2 + random.nextInt(3);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < syllables; i++) {
            sb.append(SYLLABLES[random.nextInt(SYLLABLES.length)]);
        }
        sb.setCharAt(0, Character.toUpperCase(sb.charAt(0)));
        return sb.toString();
    }

    /** Fraza z {@code words} słów. */
    String phrase(int words) {
        StringBuilder sb = new StringBuilder(word());
        for (int i = 1; i < words; i++) {
            sb.append(' ').append(word());
        }
        return sb.toString();
    }
}
