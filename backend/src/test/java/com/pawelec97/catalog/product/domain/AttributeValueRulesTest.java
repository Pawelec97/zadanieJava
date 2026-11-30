package com.pawelec97.catalog.product.domain;

import static com.pawelec97.catalog.product.domain.AttributeValue.ofBool;
import static com.pawelec97.catalog.product.domain.AttributeValue.ofDictValue;
import static com.pawelec97.catalog.product.domain.AttributeValue.ofNumber;
import static com.pawelec97.catalog.product.domain.AttributeValue.ofText;
import static org.assertj.core.api.Assertions.assertThat;

import com.pawelec97.catalog.product.domain.AttributeValueRules.Completeness;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AttributeValueRulesTest {

    @Test
    void falseAndZeroAreFilled() {
        assertThat(AttributeValueRules.isFilled(List.of(ofBool(false)))).isTrue();
        assertThat(AttributeValueRules.isFilled(List.of(ofNumber(BigDecimal.ZERO)))).isTrue();
        assertThat(AttributeValueRules.isFilled(List.of(ofDictValue(7)))).isTrue();
        assertThat(AttributeValueRules.isFilled(List.of(ofText("a")))).isTrue();
    }

    @Test
    void emptyAndWhitespaceTextIsNotFilled() {
        assertThat(AttributeValueRules.isFilled(List.of(ofText("")))).isFalse();
        assertThat(AttributeValueRules.isFilled(List.of(ofText("   \t\n")))).isFalse();
        assertThat(AttributeValueRules.isFilled(List.of(ofText(" ")))).isFalse();
        assertThat(AttributeValueRules.isFilled(List.of(ofText(null)))).isFalse();
    }

    @Test
    void missingValuesAreNotFilled() {
        assertThat(AttributeValueRules.isFilled(null)).isFalse();
        assertThat(AttributeValueRules.isFilled(List.of())).isFalse();
    }

    @Test
    void multiValueIsFilledWhenAnyElementIsFilled() {
        assertThat(AttributeValueRules.isFilled(List.of(ofText(" "), ofText("  ")))).isFalse();
        assertThat(AttributeValueRules.isFilled(List.of(ofText(" "), ofText("Kowalski")))).isTrue();
    }

    @Test
    void completenessCountsOnlyRequiredAttributes() {
        List<EffectiveAttribute> attributes = List.of(
                new EffectiveAttribute(1, true),
                new EffectiveAttribute(2, true),
                new EffectiveAttribute(3, true),
                new EffectiveAttribute(4, false));
        Map<Long, List<AttributeValue>> values = Map.of(
                1L, List.of(ofBool(false)),
                2L, List.of(ofNumber(BigDecimal.ZERO)),
                3L, List.of(ofText("  ")),
                4L, List.of(ofText("opcjonalny")));

        Completeness completeness = AttributeValueRules.completeness(attributes, values);

        assertThat(completeness).isEqualTo(new Completeness(2, 3));
        assertThat(completeness.isComplete()).isFalse();
        assertThat(AttributeValueRules.missingRequired(attributes, values)).containsExactly(3L);
    }

    @Test
    void categoryWithoutRequiredAttributesIsComplete() {
        Completeness completeness = AttributeValueRules.completeness(
                List.of(new EffectiveAttribute(1, false)), Map.of());

        assertThat(completeness).isEqualTo(new Completeness(0, 0));
        assertThat(completeness.isComplete()).isTrue();
    }
}
