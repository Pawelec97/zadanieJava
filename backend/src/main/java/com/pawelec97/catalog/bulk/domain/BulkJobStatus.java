package com.pawelec97.catalog.bulk.domain;

/**
 * {@code PENDING} → {@code RUNNING} → {@code DONE}; operacja w toku podczas restartu aplikacji kończy jako
 * {@code INTERRUPTED} (wyniki przetworzonej części zostają).
 */
public enum BulkJobStatus {
    PENDING, RUNNING, DONE, INTERRUPTED
}
