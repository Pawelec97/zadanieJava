package com.pawelec97.catalog.generator;

import java.util.Arrays;
import java.util.Random;

/**
 * Losowanie indeksu 0..n-1 z rozkładu Zipfa (P(k) ~ 1/(k+1)^s): mało pozycji bardzo
 * popularnych, długi ogon rzadkich — jak wydawnictwa (SC-005: top 1% ≥ 30% użyć).
 * Dystrybuanta liczona raz, losowanie przez wyszukiwanie binarne — O(log n).
 * Źródło losowości podawane przy losowaniu, bo produkty mają własne, deterministyczne {@link Random}.
 */
final class ZipfSampler {

    private final double[] cdf;

    ZipfSampler(int n, double exponent) {
        if (n <= 0) {
            throw new IllegalArgumentException("n must be positive: " + n);
        }
        this.cdf = new double[n];
        double sum = 0;
        for (int k = 0; k < n; k++) {
            sum += 1.0 / Math.pow(k + 1, exponent);
            cdf[k] = sum;
        }
        for (int k = 0; k < n; k++) {
            cdf[k] /= sum;
        }
    }

    int sample(Random random) {
        int index = Arrays.binarySearch(cdf, random.nextDouble());
        int k = index >= 0 ? index : -index - 1;
        return Math.min(k, cdf.length - 1);
    }
}
