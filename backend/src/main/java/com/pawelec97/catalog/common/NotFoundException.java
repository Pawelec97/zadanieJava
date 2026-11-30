package com.pawelec97.catalog.common;

/** Zasób z adresu nie istnieje; {@link com.pawelec97.catalog.common.web.ApiExceptionHandler} odpowiada {@code 404}. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
