package com.pawelec97.catalog.attribute.web.dto;

/** {@code POST /api/attributes/{id}/values} — wartość wpisana w formularzu. */
public record NewValueRequest(String value) {
}
