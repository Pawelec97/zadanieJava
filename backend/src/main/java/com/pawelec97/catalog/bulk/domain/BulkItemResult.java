package com.pawelec97.catalog.bulk.domain;

/** Wynik operacji dla jednego produktu. */
public enum BulkItemResult {
    /** Zapisano nową wartość. */
    CHANGED,
    /** Produkt odrzucił zmianę (np. wymagany atrybut aktywnego produktu) — nic nie zapisano. */
    SKIPPED,
    /** Błąd zapisu (konflikt z formularzem po ponowieniu, nieoczekiwany wyjątek). */
    FAILED
}
