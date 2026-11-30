package com.pawelec97.catalog.product.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class Ean13Test {

    @ParameterizedTest
    @ValueSource(strings = {"5901234123457", "4006381333931", "0012345678905"})
    void acceptsValidEan13IncludingLeadingZero(String ean) {
        assertThat(Ean13.isValid(ean)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"5901234123458", "590123412345", "59012341234570", "59012341234a7", "", " 5901234123457"})
    void rejectsWrongCheckDigitLengthOrCharacters(String ean) {
        assertThat(Ean13.isValid(ean)).isFalse();
    }

    @Test
    void rejectsNull() {
        assertThat(Ean13.isValid(null)).isFalse();
    }

    @Test
    void computesCheckDigit() {
        assertThat(Ean13.checkDigit("590123412345")).isEqualTo('7');
        assertThat(Ean13.checkDigit("001234567890")).isEqualTo('5');
        assertThatThrownBy(() -> Ean13.checkDigit("123")).isInstanceOf(IllegalArgumentException.class);
    }
}
