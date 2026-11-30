package com.pawelec97.catalog.dictionary.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DictionaryNormalizerTest {

    @Test
    void ignoresCaseAndSurroundingAndRepeatedWhitespace() {
        assertThat(DictionaryNormalizer.normalize("  wydawnictwo   ZNAK "))
                .isEqualTo(DictionaryNormalizer.normalize("Wydawnictwo Znak"))
                .isEqualTo("wydawnictwo znak");
    }

    @Test
    void treatsNonBreakingSpaceAndTabsAsWhitespace() {
        assertThat(DictionaryNormalizer.normalize("Wydawnictwo \tZnak")).isEqualTo("wydawnictwo znak");
    }

    @Test
    void unifiesUnicodeComposition() {
        String composed = "Café";      // é jako jeden znak
        String decomposed = "Café";   // e + akcent łączący
        assertThat(DictionaryNormalizer.normalize(decomposed)).isEqualTo(DictionaryNormalizer.normalize(composed));
    }

    @Test
    void keepsPolishDiacritics() {
        assertThat(DictionaryNormalizer.normalize("Łódź")).isEqualTo("łódź");
        assertThat(DictionaryNormalizer.normalize("Łódź")).isNotEqualTo(DictionaryNormalizer.normalize("Lodz"));
    }
}
