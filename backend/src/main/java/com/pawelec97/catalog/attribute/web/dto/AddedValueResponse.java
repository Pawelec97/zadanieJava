package com.pawelec97.catalog.attribute.web.dto;

/** {@code created == false} — taka wartość już była w słowniku (odpowiedź {@code 200} zamiast {@code 201}). */
public record AddedValueResponse(long id, String value, boolean created) {
}
