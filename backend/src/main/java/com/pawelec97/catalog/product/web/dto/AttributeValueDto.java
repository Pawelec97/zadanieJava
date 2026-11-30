package com.pawelec97.catalog.product.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Jedna wartość atrybutu w JSON (odczyt i zapis): ustawione dokładnie jedno z pól wartości; {@code label} tylko
 * w odczycie (tekst wartości słownikowej). Liczba jako tekst dziesiętny — bez utraty precyzji w JavaScripcie.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AttributeValueDto(String text, String number, Boolean bool, Long dictValueId, String label) {
}
