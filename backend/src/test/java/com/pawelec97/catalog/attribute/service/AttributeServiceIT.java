package com.pawelec97.catalog.attribute.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pawelec97.catalog.TestcontainersConfiguration;
import com.pawelec97.catalog.common.NotFoundException;
import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.dictionary.repository.DictionaryValueOption;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Podpowiedzi wartości słownika do filtra listy (FR-009). */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AttributeServiceIT {

    @Autowired
    AttributeService service;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void fixture() {
        jdbc.update("INSERT INTO dictionary (id, name) VALUES (940001, 'Podpowiedzi IT')");
        jdbc.update("""
                INSERT INTO dictionary_value (id, dictionary_id, value, normalized_value) VALUES
                  (940001, 940001, 'Znak', 'znak'), (940002, 940001, 'Bazna', 'bazna'),
                  (940003, 940001, 'Rebis', 'rebis'), (940004, 940001, '50%_Off', '50%_off')
                """);
        jdbc.update("""
                INSERT INTO attribute (id, code, name, type, multi_value, dictionary_id) VALUES
                  (940001, 'SUGGEST_IT', 'Wydawnictwo', 'DICTIONARY', false, 940001),
                  (940002, 'SUGGEST_TEXT_IT', 'Opis', 'TEXT', false, NULL)
                """);
    }

    @Test
    void prefixMatchesComeFirstAndMatchingIgnoresCaseAndSpaces() {
        assertThat(service.suggestValues(940001, "  ZN ", 20)).extracting(DictionaryValueOption::value)
                .containsExactly("Znak", "Bazna");   // „Znak” zaczyna się od frazy — przed „Bazna” mimo alfabetu
    }

    @Test
    void likeWildcardsInPhraseAreLiteral() {
        assertThat(service.suggestValues(940001, "0%_", 20)).extracting(DictionaryValueOption::value).containsExactly("50%_Off");
        assertThat(service.suggestValues(940001, "n%", 20)).isEmpty();
    }

    @Test
    void rejectsShortPhraseAndNonDictionaryAttribute() {
        assertThatThrownBy(() -> service.suggestValues(940001, "z", 20)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.suggestValues(940002, "zn", 20)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.suggestValues(999999999, "zn", 20)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void singleValueLabelOnlyFromAttributeDictionary() {
        assertThat(service.findValue(940001, 940001).value()).isEqualTo("Znak");
        assertThatThrownBy(() -> service.findValue(940001, 1)).isInstanceOf(NotFoundException.class);
    }
}
