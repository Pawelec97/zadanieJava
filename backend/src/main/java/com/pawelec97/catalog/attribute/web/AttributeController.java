package com.pawelec97.catalog.attribute.web;

import com.pawelec97.catalog.attribute.domain.AttributeType;
import com.pawelec97.catalog.attribute.service.AttributeService;
import com.pawelec97.catalog.attribute.web.dto.AddedValueResponse;
import com.pawelec97.catalog.attribute.web.dto.AttributeResponse;
import com.pawelec97.catalog.attribute.web.dto.DictionaryValueResponse;
import com.pawelec97.catalog.attribute.web.dto.NewValueRequest;
import com.pawelec97.catalog.attribute.web.mapper.AttributeMapper;
import com.pawelec97.catalog.dictionary.service.DictionaryValueRef;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Atrybuty: lista do filtra i zmiany masowej, podpowiedzi wartości słownika (filtr listy 002, pola formularza 003)
 * i dodawanie brakującej wartości z formularza (003, contracts/api.md).
 */
@RestController
public class AttributeController {

    private final AttributeService service;
    private final AttributeMapper mapper;

    public AttributeController(AttributeService service, AttributeMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    /** {@code GET /api/attributes?type=DICTIONARY} — atrybuty do filtra (002); bez {@code type} — wszystkie (004). */
    @GetMapping("/api/attributes")
    List<AttributeResponse> attributes(@RequestParam(required = false) AttributeType type) {
        return mapper.toAttributeResponses(service.findAll(type));
    }

    /** {@code GET /api/attributes/{id}/values?q=&limit=} — podpowiedzi z dużego słownika (FR-009). */
    @GetMapping("/api/attributes/{id}/values")
    List<DictionaryValueResponse> values(@PathVariable long id, @RequestParam String q,
                                         @RequestParam(defaultValue = "20") int limit) {
        return mapper.toValueResponses(service.suggestValues(id, q, limit));
    }

    /** {@code GET /api/attributes/{id}/values/{valueId}} — etykieta wartości z linku; 404, gdy spoza słownika. */
    @GetMapping("/api/attributes/{id}/values/{valueId}")
    DictionaryValueResponse value(@PathVariable long id, @PathVariable long valueId) {
        return mapper.toResponse(service.findValue(id, valueId));
    }

    /** Nowa wartość — {@code 201}; równa istniejącej po normalizacji — istniejąca pozycja z {@code 200}. */
    @PostMapping("/api/attributes/{id}/values")
    ResponseEntity<AddedValueResponse> addValue(@PathVariable long id, @RequestBody NewValueRequest request) {
        DictionaryValueRef added = service.addValue(id, request == null ? null : request.value());
        return ResponseEntity.status(added.created() ? HttpStatus.CREATED : HttpStatus.OK).body(mapper.toResponse(added));
    }
}
