package com.pawelec97.catalog.product;

import java.util.Map;

/**
 * Odrzucenie zapisu z błędami per pole (konstytucja II): klucz to pole ({@code name},
 * {@code ean}, {@code categoryId}, {@code attributes.<kod>}), wartość — kod powodu.
 * W specu 003 mapowane na ProblemDetail.
 */
public class ProductValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public ProductValidationException(Map<String, String> fieldErrors) {
        super("Product validation failed: " + fieldErrors);
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> fieldErrors() {
        return fieldErrors;
    }
}
