package com.pawelec97.catalog.attribute.service;

import com.pawelec97.catalog.attribute.domain.Attribute;
import com.pawelec97.catalog.attribute.domain.AttributeType;
import com.pawelec97.catalog.attribute.repository.AttributeRepository;
import com.pawelec97.catalog.common.NotFoundException;
import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.dictionary.domain.DictionaryNormalizer;
import com.pawelec97.catalog.dictionary.repository.DictionaryValueOption;
import com.pawelec97.catalog.dictionary.service.DictionaryService;
import com.pawelec97.catalog.dictionary.service.DictionaryValueRef;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class AttributeServiceImpl implements AttributeService {

    static final int MIN_QUERY = 2;
    static final int MAX_LIMIT = 20;
    static final int MAX_VALUE_LENGTH = 255;

    private final AttributeRepository attributes;
    private final DictionaryService dictionaries;

    public AttributeServiceImpl(AttributeRepository attributes, DictionaryService dictionaries) {
        this.attributes = attributes;
        this.dictionaries = dictionaries;
    }

    @Override
    public List<Attribute> findAll(AttributeType type) {
        return type == null
                ? attributes.findAllByOrderByNameAscIdAsc()
                : attributes.findByTypeOrderByNameAscIdAsc(type);
    }

    /** Długość frazy liczona po normalizacji — ta sama reguła co unikalność słownika (research R9). */
    @Override
    public List<DictionaryValueOption> suggestValues(long attributeId, String phrase, int limit) {
        long dictionaryId = dictionaryOf(attributeId);
        String normalized = DictionaryNormalizer.normalize(phrase);
        if (normalized.codePointCount(0, normalized.length()) < MIN_QUERY) {
            throw ValidationException.of("q", "MIN_LENGTH_2");
        }
        return dictionaries.suggest(dictionaryId, phrase, Math.clamp(limit, 1, MAX_LIMIT));
    }

    @Override
    public DictionaryValueOption findValue(long attributeId, long valueId) {
        return dictionaries.findValue(dictionaryOf(attributeId), valueId)
                .orElseThrow(() -> new NotFoundException("Value not in attribute dictionary"));
    }

    /** Od razu do słownika (Clarifications Q2), przez {@link DictionaryService#addValue} (003, FR-016/017). */
    @Override
    public DictionaryValueRef addValue(long attributeId, String value) {
        long dictionaryId = dictionaryOf(attributeId);
        if (value == null || value.isBlank()) {
            throw ValidationException.of("value", "REQUIRED");
        }
        if (value.strip().length() > MAX_VALUE_LENGTH) {
            throw ValidationException.of("value", "TOO_LONG");
        }
        return dictionaries.addValue(dictionaryId, value);
    }

    private long dictionaryOf(long attributeId) {
        Attribute attribute = attributes.findById(attributeId)
                .orElseThrow(() -> new NotFoundException("Attribute not found"));
        if (attribute.getDictionary() == null) {
            throw ValidationException.of("attributeId", "NOT_DICTIONARY_ATTRIBUTE");
        }
        return attribute.getDictionary().getId();
    }
}
