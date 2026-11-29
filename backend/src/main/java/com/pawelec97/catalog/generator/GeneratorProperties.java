package com.pawelec97.catalog.generator;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Rozmiar i ziarno generowanych danych (FR-019, research R6). Stałe ziarno → ten sam zbiór
 * przy każdym czystym starcie (powtarzalne EXPLAIN w README i testy).
 */
@ConfigurationProperties("catalog.generator")
public record GeneratorProperties(
        long seed,
        int products,
        int categories,
        int attributes,
        int dictionaryValues,
        int avgValuesPerProduct) {
}
