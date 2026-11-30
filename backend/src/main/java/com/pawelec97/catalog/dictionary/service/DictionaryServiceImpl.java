package com.pawelec97.catalog.dictionary.service;

import com.pawelec97.catalog.dictionary.domain.DictionaryNormalizer;
import com.pawelec97.catalog.dictionary.repository.DictionaryValueOption;
import com.pawelec97.catalog.dictionary.repository.DictionaryValueRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dodawanie wartości do słownika z formularza (FR-007, FR-008, research R7) przez
 * {@code INSERT … ON CONFLICT DO NOTHING}; gdy nic nie wstawiono, następny SELECT (READ COMMITTED) widzi już
 * zatwierdzony wiersz — w słowniku jest dokładnie jedna pozycja. „Najpierw SELECT, potem INSERT” miałoby wyścig
 * między tymi dwoma krokami.
 */
@Service
public class DictionaryServiceImpl implements DictionaryService {

    static final int VALUE_MAX = 255;

    private final DictionaryValueRepository values;

    public DictionaryServiceImpl(DictionaryValueRepository values) {
        this.values = values;
    }

    @Override
    public List<DictionaryValueOption> suggest(long dictionaryId, String phrase, int limit) {
        return values.suggest(dictionaryId, DictionaryNormalizer.normalize(phrase), limit);
    }

    @Override
    public Optional<DictionaryValueOption> findValue(long dictionaryId, long valueId) {
        return values.findInDictionary(dictionaryId, valueId);
    }

    @Override
    @Transactional
    public DictionaryValueRef addValue(long dictionaryId, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new IllegalArgumentException("Dictionary value must not be blank");
        }
        String value = rawValue.strip();
        if (value.length() > VALUE_MAX) {
            throw new IllegalArgumentException("Dictionary value longer than " + VALUE_MAX);
        }
        String normalized = DictionaryNormalizer.normalize(value);

        Optional<Long> inserted = values.insertIfAbsent(dictionaryId, value, normalized);
        if (inserted.isPresent()) {
            return new DictionaryValueRef(inserted.get(), value, true);
        }
        DictionaryValueOption existing = values.getByNormalizedValue(dictionaryId, normalized);
        return new DictionaryValueRef(existing.id(), existing.value(), false);
    }
}
