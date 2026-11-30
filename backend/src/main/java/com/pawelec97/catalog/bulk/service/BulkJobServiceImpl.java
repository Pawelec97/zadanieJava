package com.pawelec97.catalog.bulk.service;

import com.pawelec97.catalog.attribute.domain.Attribute;
import com.pawelec97.catalog.attribute.repository.AttributeRepository;
import com.pawelec97.catalog.bulk.domain.BulkChange;
import com.pawelec97.catalog.bulk.domain.BulkJobStatus;
import com.pawelec97.catalog.bulk.repository.BulkJobReport;
import com.pawelec97.catalog.bulk.repository.BulkJobRepository;
import com.pawelec97.catalog.bulk.repository.BulkJobSummary;
import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.dictionary.repository.DictionaryValueRepository;
import com.pawelec97.catalog.product.domain.AttributeValue;
import com.pawelec97.catalog.product.domain.AttributeValueRules;
import com.pawelec97.catalog.product.repository.ProductListCriteria;
import com.pawelec97.catalog.product.service.ProductValidator;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Przyjęcie zmiany masowej i odczyt raportu (research R1, R2, R5, R6). Przyjęcie tylko zapisuje definicję
 * i snapshot zbioru — przetwarzanie robi {@link BulkJobWorker} w tle, więc odpowiedź wraca od razu (FR-005).
 */
@Service
public class BulkJobServiceImpl implements BulkJobService {

    static final int FILTER_MAX = 2000;
    static final int EXAMPLES_PER_REASON = 5;
    static final int RECENT_MAX = 20;

    /** Parametry stronicowania i sortowania listy nie zmieniają zbioru — pomijamy je w filtrze operacji. */
    private static final Set<String> NOT_FILTERS = Set.of("page", "size", "sort", "dir");

    private final BulkJobRepository jobs;
    private final AttributeRepository attributes;
    private final DictionaryValueRepository dictionaryValues;

    public BulkJobServiceImpl(BulkJobRepository jobs, AttributeRepository attributes,
                              DictionaryValueRepository dictionaryValues) {
        this.jobs = jobs;
        this.attributes = attributes;
        this.dictionaryValues = dictionaryValues;
    }

    /**
     * Definicja sprawdzana przed startem (FR-004) — błędy przy polach, nie dla każdego produktu osobno.
     * Job i snapshot w jednej transakcji: zbiór ustalony w chwili przyjęcia (FR-006).
     */
    @Override
    @Transactional
    public BulkJobAccepted create(BulkJobCommand command) {
        Map<String, String> errors = new LinkedHashMap<>();
        Attribute attribute = attribute(command.attributeId(), errors);
        AttributeValue value = command.clear() || attribute == null ? null : value(attribute, command.value(), errors);
        ProductListCriteria criteria = selection(command, errors);
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }

        boolean manual = criteria == null;
        long jobId = jobs.insert(new BulkChange(attribute.getId(), value), manual ? null : command.filter());
        int total = manual ? jobs.insertItems(jobId, command.productIds()) : jobs.insertItems(jobId, criteria);
        if (total == 0) {
            // Rollback całej operacji — job bez produktów nie powstaje.
            throw ValidationException.of("selection", "EMPTY");
        }
        jobs.updateTotal(jobId, total);
        return new BulkJobAccepted(jobId, BulkJobStatus.PENDING, total);
    }

    @Override
    public Optional<BulkJobReport> findReport(long id) {
        return jobs.findReport(id, EXAMPLES_PER_REASON);
    }

    @Override
    public List<BulkJobSummary> findRecent(int limit) {
        return jobs.findRecent(Math.clamp(limit, 1, RECENT_MAX));
    }

    private Attribute attribute(Long attributeId, Map<String, String> errors) {
        if (attributeId == null) {
            errors.put("attributeId", "REQUIRED");
            return null;
        }
        Optional<Attribute> found = attributes.findById(attributeId);
        if (found.isEmpty()) {
            errors.put("attributeId", "NOT_FOUND");
        }
        return found.orElse(null);
    }

    /** Ta sama reguła typu wartości co zapis produktu ({@link ProductValidator#checkValue}). */
    private AttributeValue value(Attribute attribute, AttributeValue value, Map<String, String> errors) {
        // Pusta wartość to nie „ustaw”, tylko „wyczyść” — musi być wybrana jawnie.
        if (value == null || !AttributeValueRules.isFilled(List.of(value))) {
            errors.put("value", "REQUIRED");
            return null;
        }
        Map<Long, Long> dictionaryOfValue = value.dictValueId() == null
                ? Map.of()
                : dictionaryValues.dictionaryIdsOf(Set.of(value.dictValueId()));
        Long dictionaryId = attribute.getDictionary() == null ? null : attribute.getDictionary().getId();
        String error = ProductValidator.checkValue(attribute.getType(), dictionaryId, value, dictionaryOfValue);
        if (error != null) {
            errors.put("value", error);
            return null;
        }
        return value;
    }

    /** {@code null} dla ręcznego wyboru; kryteria listy dla filtra (błędy kryteriów jak w 002). */
    private ProductListCriteria selection(BulkJobCommand command, Map<String, String> errors) {
        if ((command.productIds() == null) == (command.filter() == null)) {
            errors.put("selection", "REQUIRED");
            return null;
        }
        if (command.productIds() != null) {
            if (command.productIds().isEmpty()) {
                errors.put("selection", "EMPTY");
            }
            return null;
        }
        if (command.filter().length() > FILTER_MAX) {
            errors.put("selection", "TOO_LONG");
            return null;
        }
        try {
            return ProductListCriteria.from(parseQuery(command.filter()));
        } catch (ValidationException e) {
            errors.putAll(e.errors());
            return null;
        }
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> params = new LinkedHashMap<>();
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String val = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            if (!NOT_FILTERS.contains(key)) {
                params.put(key, val);
            }
        }
        return params;
    }
}
