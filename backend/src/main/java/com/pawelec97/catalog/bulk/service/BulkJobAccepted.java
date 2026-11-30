package com.pawelec97.catalog.bulk.service;

import com.pawelec97.catalog.bulk.domain.BulkJobStatus;

/** Przyjęta operacja: numer do odpytywania o status i liczba produktów ustalona w chwili przyjęcia. */
public record BulkJobAccepted(long id, BulkJobStatus status, int total) {
}
