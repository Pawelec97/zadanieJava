package com.pawelec97.catalog.common;

import java.util.Map;

/**
 * Odrzucenie żądania z błędami przypisanymi do pól (konstytucja II): klucz to pole albo parametr
 * ({@code name}, {@code ean}, {@code attributes.<kod>}, {@code page}, …), wartość — kod powodu.
 * {@link com.pawelec97.catalog.common.web.ApiExceptionHandler} zamienia go na {@code 400} ProblemDetail z mapą {@code errors}.
 */
public class ValidationException extends RuntimeException {

    private final Map<String, String> errors;

    public ValidationException(Map<String, String> errors) {
        super("Validation failed: " + errors);
        this.errors = Map.copyOf(errors);
    }

    public static ValidationException of(String field, String code) {
        return new ValidationException(Map.of(field, code));
    }

    public Map<String, String> errors() {
        return errors;
    }
}
