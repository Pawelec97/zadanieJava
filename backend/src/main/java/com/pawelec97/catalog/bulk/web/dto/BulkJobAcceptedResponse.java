package com.pawelec97.catalog.bulk.web.dto;

import com.pawelec97.catalog.bulk.domain.BulkJobStatus;

/** Odpowiedź {@code 202}: numer operacji do odpytywania o status i liczba produktów. */
public record BulkJobAcceptedResponse(long id, BulkJobStatus status, int total) {
}
