package com.pawelec97.catalog.product;

import java.util.Map;

/** Nieprawidłowe parametry listy — klucz to nazwa parametru, wartość to kod (contracts/api.md 002). */
public class ListParametersException extends RuntimeException {

    private final Map<String, String> errors;

    public ListParametersException(Map<String, String> errors) {
        super("Invalid list parameters: " + errors);
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> errors() {
        return errors;
    }
}
