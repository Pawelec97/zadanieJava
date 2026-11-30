package com.pawelec97.catalog.bulk.domain;

/** Wynik dla jednego produktu; {@code reason} — kod powodu dla {@code SKIPPED} i {@code FAILED}. */
public record BulkItemOutcome(long productId, BulkItemResult result, String reason) {
}
