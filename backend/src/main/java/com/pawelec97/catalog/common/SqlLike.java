package com.pawelec97.catalog.common;

/** Wzorce {@code LIKE} budowane z tekstu użytkownika. */
public final class SqlLike {

    private SqlLike() {
    }

    /** Znaki specjalne LIKE ({@code %}, {@code _}, {@code \}) dosłownie; zapytanie musi mieć {@code ESCAPE '\'}. */
    public static String escape(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    public static String contains(String text) {
        return "%" + escape(text) + "%";
    }

    public static String startsWith(String text) {
        return escape(text) + "%";
    }
}
