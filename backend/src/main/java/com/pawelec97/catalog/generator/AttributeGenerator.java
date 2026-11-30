package com.pawelec97.catalog.generator;

import com.pawelec97.catalog.attribute.domain.AttributeType;
import com.pawelec97.catalog.dictionary.domain.DictionaryNormalizer;
import com.pawelec97.catalog.generator.CategoryTreeGenerator.GenCategory;
import com.pawelec97.catalog.product.domain.EffectiveAttribute;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Słowniki, atrybuty i ich przypisania do kategorii (research R6).
 * Przypisania: ogólne wyżej, specyficzne niżej; ~10% węzłów zaostrza wymaganie atrybutu
 * opcjonalnego u przodka. Nowy atrybut nigdy nie powtarza się na ścieżce, więc „opcjonalny
 * pod wymaganym” nie powstaje (FR-005a) — z konstrukcji, sprawdzane też testem na bazie.
 */
final class AttributeGenerator {

    /**
     * Udział słownika w łącznej liczbie wartości; Producent współdzielony przez kilka atrybutów.
     * Małe słowniki mają realne rozmiary (przy 50 tys.: 60 krajów, 30 języków, po 40 kolorów
     * i materiałów) — muszą się zmieścić w listach słów z {@link NameGenerator}.
     */
    private static final List<Map.Entry<String, Double>> DICTIONARIES = List.of(
            Map.entry("Producent", 0.50),
            Map.entry("Marka", 0.30),
            Map.entry("Seria", 0.1966),
            Map.entry("Kraj", 0.0012),
            Map.entry("Język", 0.0006),
            Map.entry("Kolor", 0.0008),
            Map.entry("Materiał", 0.0008));

    private static final int ROOT_ATTRIBUTES = 6;
    private static final int LEVEL_ATTRIBUTES = 4;
    private static final double REQUIRED_SHARE = 0.4;
    private static final double TIGHTENING_SHARE = 0.1;
    private static final double MULTI_VALUE_SHARE = 0.2;

    record GenDictionary(long id, String name) {
    }

    record GenDictValue(long id, long dictionaryId, String value, String normalizedValue) {
    }

    record GenAttribute(long id, String code, String name, AttributeType type, boolean multiValue,
                        Long dictionaryId) {
    }

    record GenAssignment(long categoryId, long attributeId, boolean required) {
    }

    record CatalogDefinition(
            List<GenDictionary> dictionaries,
            List<GenDictValue> dictValues,
            List<GenAttribute> attributes,
            List<GenAssignment> assignments,
            Map<Long, long[]> valueIdsByDictionary,
            Map<Long, List<EffectiveAttribute>> effectiveAttributesByLeaf) {
    }

    private final Random random;
    private final NameGenerator names;
    private final Set<String> usedAttributeNames = new HashSet<>();

    AttributeGenerator(Random random, NameGenerator names) {
        this.random = random;
        this.names = names;
    }

    CatalogDefinition generate(List<GenCategory> categories, int attributeCount, int dictionaryValueCount) {
        List<GenDictionary> dictionaries = new ArrayList<>();
        List<GenDictValue> values = new ArrayList<>();
        Map<Long, long[]> valueIdsByDictionary = new HashMap<>();
        generateDictionaries(dictionaryValueCount, dictionaries, values, valueIdsByDictionary);

        List<GenAttribute> attributes = generateAttributes(attributeCount, dictionaries);
        List<GenAssignment> assignments = new ArrayList<>();
        Map<Long, List<EffectiveAttribute>> effectiveByLeaf =
                assign(categories, attributes, assignments);

        return new CatalogDefinition(dictionaries, values, attributes, assignments,
                valueIdsByDictionary, effectiveByLeaf);
    }

    private void generateDictionaries(int total, List<GenDictionary> dictionaries,
                                      List<GenDictValue> values, Map<Long, long[]> valueIdsByDictionary) {
        int remaining = total;
        for (int i = 0; i < DICTIONARIES.size(); i++) {
            var spec = DICTIONARIES.get(i);
            boolean last = i == DICTIONARIES.size() - 1;
            int size = last ? remaining : Math.max(2, (int) Math.round(total * spec.getValue()));
            size = Math.max(2, Math.min(size, remaining - 2 * (DICTIONARIES.size() - 1 - i)));
            remaining -= size;

            long dictionaryId = dictionaries.size() + 1;
            dictionaries.add(new GenDictionary(dictionaryId, spec.getKey()));
            long[] ids = new long[size];
            Set<String> seen = new HashSet<>();
            for (int k = 0; k < size; k++) {
                String value = uniqueValue(spec.getKey(), seen, k);
                long id = values.size() + 1;
                values.add(new GenDictValue(id, dictionaryId, value, DictionaryNormalizer.normalize(value)));
                ids[k] = id;
            }
            valueIdsByDictionary.put(dictionaryId, ids);
        }
    }

    /** Unikalność po normalizacji — ta sama reguła co przy dodawaniu z formularza. */
    private String uniqueValue(String dictionaryName, Set<String> seen, int index) {
        for (int attempt = 0; attempt < 20; attempt++) {
            String candidate = names.dictionaryValue(dictionaryName);
            if (seen.add(DictionaryNormalizer.normalize(candidate))) {
                return candidate;
            }
        }
        String fallback = names.dictionaryValue(dictionaryName) + " " + index;
        seen.add(DictionaryNormalizer.normalize(fallback));
        return fallback;
    }

    private List<GenAttribute> generateAttributes(int count, List<GenDictionary> dictionaries) {
        GenDictionary producer = dictionaries.getFirst();
        List<GenAttribute> attributes = new ArrayList<>(count);
        // Pierwsze atrybuty deterministyczne: każdy typ, wielowartościowe i współdzielony słownik.
        addAttribute(attributes, AttributeType.TEXT, true, List.of());
        addAttribute(attributes, AttributeType.TEXT, false, List.of());
        addAttribute(attributes, AttributeType.NUMBER, false, List.of());
        addAttribute(attributes, AttributeType.BOOLEAN, false, List.of());
        addAttribute(attributes, AttributeType.DICTIONARY, false, List.of(producer));
        addAttribute(attributes, AttributeType.DICTIONARY, true, List.of(producer));
        while (attributes.size() < count) {
            double r = random.nextDouble();
            AttributeType type = r < 0.30 ? AttributeType.TEXT
                    : r < 0.60 ? AttributeType.NUMBER
                    : r < 0.75 ? AttributeType.BOOLEAN
                    : AttributeType.DICTIONARY;
            boolean multi = (type == AttributeType.TEXT || type == AttributeType.DICTIONARY)
                    && random.nextDouble() < MULTI_VALUE_SHARE;
            addAttribute(attributes, type, multi, type == AttributeType.DICTIONARY ? dictionaries : List.of());
        }
        return attributes;
    }

    /**
     * Nazwy atrybutów bez powtórzeń — w formularzu i filtrach dwa „Wzory blatu” byłyby nie do odróżnienia.
     * Atrybut słownikowy losuje słownik razem z nazwą, więc gdy nazwy jednego słownika się skończą,
     * trafia do innego.
     */
    private void addAttribute(List<GenAttribute> attributes, AttributeType type, boolean multi,
                              List<GenDictionary> dictionaryChoices) {
        for (int attempt = 0; attempt < 1000; attempt++) {
            GenDictionary dictionary = dictionaryChoices.isEmpty()
                    ? null : dictionaryChoices.get(random.nextInt(dictionaryChoices.size()));
            String name = names.attribute(type, dictionary == null ? null : dictionary.name());
            if (usedAttributeNames.add(name)) {
                long id = attributes.size() + 1;
                Long dictionaryId = dictionary == null ? null : dictionary.id();
                attributes.add(new GenAttribute(id, "attr_%03d".formatted(id), name, type, multi, dictionaryId));
                return;
            }
        }
        throw new IllegalStateException("Za mało słów na unikalne nazwy atrybutów typu " + type);
    }

    /**
     * Przypisania węzeł po węźle (rodzic zawsze przed dzieckiem), z efektywnym zestawem
     * dziedziczonym w dół: attributeId → required (OR po ścieżce).
     */
    private Map<Long, List<EffectiveAttribute>> assign(List<GenCategory> categories, List<GenAttribute> attributes,
                                                       List<GenAssignment> assignments) {
        Map<Long, Map<Long, Boolean>> effectiveByCategory = new HashMap<>();
        Map<Long, List<EffectiveAttribute>> effectiveByLeaf = new HashMap<>();

        for (GenCategory category : categories) {
            Map<Long, Boolean> inherited = category.parentId() == null
                    ? Map.of()
                    : effectiveByCategory.get(category.parentId());
            Map<Long, Boolean> effective = new LinkedHashMap<>(inherited);

            int newAttributes = (category.parentId() == null ? ROOT_ATTRIBUTES : LEVEL_ATTRIBUTES)
                    + random.nextInt(3);
            for (int i = 0; i < newAttributes; i++) {
                long attributeId = pickNotOnPath(attributes, effective);
                if (attributeId < 0) {
                    break;
                }
                boolean required = random.nextDouble() < REQUIRED_SHARE;
                assignments.add(new GenAssignment(category.id(), attributeId, required));
                effective.put(attributeId, required);
            }

            // Zaostrzamy tylko atrybut odziedziczony — nie ten dodany przed chwilą w tym samym węźle
            // (inaczej powstałoby drugie przypisanie (category, attribute)).
            if (category.parentId() != null && random.nextDouble() < TIGHTENING_SHARE) {
                List<Long> optionalOnPath = inherited.entrySet().stream()
                        .filter(e -> !e.getValue())
                        .map(Map.Entry::getKey)
                        .toList();
                if (!optionalOnPath.isEmpty()) {
                    long attributeId = optionalOnPath.get(random.nextInt(optionalOnPath.size()));
                    assignments.add(new GenAssignment(category.id(), attributeId, true));
                    effective.put(attributeId, true);
                }
            }

            effectiveByCategory.put(category.id(), effective);
            if (category.leaf()) {
                effectiveByLeaf.put(category.id(), effective.entrySet().stream()
                        .map(e -> new EffectiveAttribute(e.getKey(), e.getValue()))
                        .toList());
            }
        }
        return effectiveByLeaf;
    }

    private long pickNotOnPath(List<GenAttribute> attributes, Map<Long, Boolean> effective) {
        if (effective.size() >= attributes.size()) {
            return -1;
        }
        while (true) {
            long candidate = attributes.get(random.nextInt(attributes.size())).id();
            if (!effective.containsKey(candidate)) {
                return candidate;
            }
        }
    }
}
