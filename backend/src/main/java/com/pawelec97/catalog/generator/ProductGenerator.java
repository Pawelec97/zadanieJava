package com.pawelec97.catalog.generator;

import com.pawelec97.catalog.attribute.domain.AttributeType;
import com.pawelec97.catalog.generator.AttributeGenerator.CatalogDefinition;
import com.pawelec97.catalog.generator.AttributeGenerator.GenAttribute;
import com.pawelec97.catalog.product.domain.AttributeValue;
import com.pawelec97.catalog.product.domain.AttributeValueRules;
import com.pawelec97.catalog.product.domain.AttributeValueRules.Completeness;
import com.pawelec97.catalog.product.domain.Ean13;
import com.pawelec97.catalog.product.domain.EffectiveAttribute;
import com.pawelec97.catalog.product.domain.ProductStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Produkty i ich wartości (FR-019, FR-021, FR-022). {@link #generate(long)} jest deterministyczne
 * dla danego id (własny {@link Random} z ziarna i id), więc migracja może przejść dwa razy:
 * najpierw wiersze {@code product}, potem {@code product_attribute_value} — bez trzymania
 * ~4 mln wartości w pamięci. Kompletność i status liczy {@link AttributeValueRules} (research R5).
 */
final class ProductGenerator {

    private static final double ACTIVE_SHARE = 0.70;
    private static final double COMPLETE_DRAFT_SHARE = 0.20;
    private static final double OPTIONAL_FILL_SHARE = 0.45;
    private static final double BLANK_TEXT_SHARE = 0.30;
    private static final long EAN_MULTIPLIER = 7_919_993L;   // względnie pierwsza z 10 → bijekcja mod 10^12
    private static final long EAN_OFFSET = 123_456_789L;
    private static final long EAN_SPACE = 1_000_000_000_000L;
    private static final Instant MODIFIED_BASE = Instant.parse("2026-11-01T00:00:00Z");
    private static final int MODIFIED_SPAN_SECONDS = 730 * 24 * 3600;

    record GeneratedProduct(long id, String ean, String name, long categoryId, ProductStatus status,
                            Instant modifiedAt, Completeness completeness,
                            Map<Long, List<AttributeValue>> values) {
    }

    private final long seed;
    private final List<Long> leafIds;
    private final ZipfSampler leafSampler;
    private final Map<Long, List<EffectiveAttribute>> effectiveByLeaf;
    private final Map<Long, GenAttribute> attributes;
    private final Map<Long, long[]> valueIdsByDictionary;
    private final Map<Long, ZipfSampler> dictionarySamplers;

    ProductGenerator(long seed, CatalogDefinition definition) {
        this.seed = seed;
        this.effectiveByLeaf = definition.effectiveAttributesByLeaf();
        List<Long> leaves = new ArrayList<>(effectiveByLeaf.keySet());
        Collections.sort(leaves);
        Collections.shuffle(leaves, new Random(seed));     // popularność liścia niezależna od id
        this.leafIds = leaves;
        this.leafSampler = new ZipfSampler(leaves.size(), 0.8);
        this.attributes = definition.attributes().stream()
                .collect(Collectors.toMap(GenAttribute::id, Function.identity()));
        this.valueIdsByDictionary = definition.valueIdsByDictionary();
        this.dictionarySamplers = new HashMap<>();
        valueIdsByDictionary.forEach((id, ids) -> dictionarySamplers.put(id, new ZipfSampler(ids.length, 1.0)));
    }

    GeneratedProduct generate(long id) {
        Random random = new Random(seed * 1_000_003L + id);
        NameGenerator names = new NameGenerator(random);

        long categoryId = leafIds.get(leafSampler.sample(random));
        List<EffectiveAttribute> effective = effectiveByLeaf.get(categoryId);

        boolean active = random.nextDouble() < ACTIVE_SHARE;
        boolean complete = active || random.nextDouble() < COMPLETE_DRAFT_SHARE;
        Set<Long> droppedRequired = complete ? Set.of() : pickDropped(effective, random);

        Map<Long, List<AttributeValue>> values = new LinkedHashMap<>();
        for (EffectiveAttribute attribute : effective) {
            GenAttribute definition = attributes.get(attribute.attributeId());
            if (droppedRequired.contains(attribute.attributeId())) {
                // Część „brakujących” to tekst z samych spacji — w bazie jest, ale nie jest uzupełniony.
                if (definition.type() == AttributeType.TEXT && random.nextDouble() < BLANK_TEXT_SHARE) {
                    values.put(attribute.attributeId(), List.of(AttributeValue.ofText("   ")));
                }
                continue;
            }
            if (attribute.required() || random.nextDouble() < OPTIONAL_FILL_SHARE) {
                values.put(attribute.attributeId(), randomValues(definition, random, names));
            }
        }

        Completeness completeness = AttributeValueRules.completeness(effective, values);
        // DRAFT „niekompletny” w liściu bez wymaganych atrybutów wychodzi kompletny — to poprawne.
        ProductStatus status = active ? ProductStatus.ACTIVE : ProductStatus.DRAFT;
        Instant modifiedAt = MODIFIED_BASE.minusSeconds(random.nextInt(MODIFIED_SPAN_SECONDS));
        return new GeneratedProduct(id, ean(id), names.product(), categoryId,
                status, modifiedAt, completeness, values);
    }

    /** Unikalny EAN-13 z id: mnożenie mod 10^12 przez liczbę względnie pierwszą z 10 to bijekcja. */
    static String ean(long id) {
        String first12 = "%012d".formatted(Math.floorMod(id * EAN_MULTIPLIER + EAN_OFFSET, EAN_SPACE));
        return first12 + Ean13.checkDigit(first12);
    }

    private static Set<Long> pickDropped(List<EffectiveAttribute> effective, Random random) {
        List<Long> required = effective.stream()
                .filter(EffectiveAttribute::required)
                .map(EffectiveAttribute::attributeId)
                .collect(Collectors.toCollection(ArrayList::new));
        if (required.isEmpty()) {
            return Set.of();
        }
        Collections.shuffle(required, random);
        int drop = 1 + random.nextInt(Math.min(3, required.size()));
        return new HashSet<>(required.subList(0, drop));
    }

    private List<AttributeValue> randomValues(GenAttribute attribute, Random random, NameGenerator names) {
        int count = attribute.multiValue() ? 1 + random.nextInt(3) : 1;
        Set<AttributeValue> distinct = new LinkedHashSet<>();
        for (int i = 0; i < count; i++) {
            distinct.add(randomValue(attribute, random, names));
        }
        return List.copyOf(distinct);
    }

    private AttributeValue randomValue(GenAttribute attribute, Random random, NameGenerator names) {
        return switch (attribute.type()) {
            case TEXT -> AttributeValue.ofText(names.textValue());
            case NUMBER -> AttributeValue.ofNumber(BigDecimal.valueOf(random.nextInt(100_000), random.nextInt(5)));
            case BOOLEAN -> AttributeValue.ofBool(random.nextBoolean());
            case DICTIONARY -> {
                long[] ids = valueIdsByDictionary.get(attribute.dictionaryId());
                yield AttributeValue.ofDictValue(ids[dictionarySamplers.get(attribute.dictionaryId()).sample(random)]);
            }
        };
    }
}
