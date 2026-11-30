package com.pawelec97.catalog.product.domain;

/**
 * EAN-13: dokładnie 13 cyfr, ostatnia to cyfra kontrolna (wagi 1,3,1,3… od lewej).
 * Przechowywany jako tekst — zera wiodące są częścią kodu (konstytucja II).
 */
public final class Ean13 {

    private Ean13() {
    }

    public static boolean isValid(String ean) {
        if (ean == null || ean.length() != 13 || !ean.chars().allMatch(Ean13::isAsciiDigit)) {
            return false;
        }
        return ean.charAt(12) == checkDigit(ean.substring(0, 12));
    }

    /** Cyfra kontrolna dla 12 pierwszych cyfr — używana też przez generator. */
    public static char checkDigit(String first12) {
        if (first12 == null || first12.length() != 12 || !first12.chars().allMatch(Ean13::isAsciiDigit)) {
            throw new IllegalArgumentException("Expected 12 digits: " + first12);
        }
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            int digit = first12.charAt(i) - '0';
            sum += (i % 2 == 0) ? digit : digit * 3;
        }
        return (char) ('0' + (10 - sum % 10) % 10);
    }

    private static boolean isAsciiDigit(int c) {
        return c >= '0' && c <= '9';
    }
}
