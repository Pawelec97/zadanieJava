---

description: "Lista zadań dla 001 — model danych i generator"
---

# Tasks: Model danych katalogu i generator danych

**Input**: `specs/001-data-model-and-generator/` — plan.md, spec.md, research.md, data-model.md,
contracts/readiness.md, quickstart.md

**Tests**: tylko tam, gdzie jest ryzyko (konstytucja IV): `isFilled`/kompletność, niezmiennik
ACTIVE, duplikaty słownika (w tym równoczesne), niezmienniki po generatorze, EAN. Testy integracyjne
na Testcontainers, uruchamiane w WSL: `cd /mnt/d/zadanieJava/backend && ./mvnw test`.

**Organization**: kolejność wynika z zależności — generator (US1, MVP) potrzebuje czystych reguł
domenowych, więc są w fazie fundamentów; ścieżka zapisu z walidacją (US2–US5) korzysta z tych samych
reguł. Każda porcja kończy się działającą wersją i **propozycją commita** (commit robi Paweł).

## Format: `[ID] [P?] [Story] Opis`

- **[P]**: można robić równolegle (inne pliki, brak zależności od niedokończonych zadań)
- **[Story]**: historia ze spec.md (US1–US5)
- Ścieżki względem korzenia repo; pakiet bazowy `backend/src/main/java/com/pawelec97/catalog/`
  skracany jako `…/catalog/`, testy `backend/src/test/java/com/pawelec97/catalog/` jako `…/test/`

---

## Phase 1: Setup

- [X] T001 Dodać Maven Wrapper (Maven 3.9.x) w `backend/` (`backend/mvnw`, `backend/mvnw.cmd`, `backend/.mvn/wrapper/maven-wrapper.properties`); `mvnw` z bitem wykonywalnym w gicie; sprawdzić `./mvnw -v` w WSL
- [X] T002 Konfiguracja testów: `…/test/TestcontainersConfiguration.java` (`@TestConfiguration`, `PostgreSQLContainer("postgres:16")` z `@ServiceConnection`) i smoke test `…/test/CatalogApplicationTests.java` (kontekst startuje na Testcontainers); sprawdzić `./mvnw test` w WSL

**Commit**: `chore(backend): add maven wrapper and testcontainers setup`

---

## Phase 2: Foundational (blokuje wszystkie historie)

### Schemat

- [X] T003 Migracja `backend/src/main/resources/db/migration/V1__schema.sql`: tabele, CHECK-i, UNIQUE i FK zgodnie z data-model.md — `category.*` (w tym `category.path` UNIQUE), `attribute.*` (w tym `attribute.type`, `attribute.dictionary_id`), `category_attribute.*`, `dictionary.*`, `dictionary_value.*` (UNIQUE `dictionary_value.dictionary_id`+`dictionary_value.normalized_value`), `product.*` (w tym `product.ean`, `product.status`, `product.required_total`, CHECK niezmiennika), `product_attribute_value.*` (CHECK „dokładnie jedna kolumna”, `product_attribute_value.value_num`, `product_attribute_value.value_text`); indeksy z sekcji „Indeksy / V1”; sekwencje per tabela z `INCREMENT BY 50` (research R4, zgodne z `allocationSize`)

### Encje JPA (tylko mapowanie, `ddl-auto: validate`)

- [X] T004 [P] Encje `…/catalog/category/Category.java` oraz `…/catalog/attribute/Attribute.java`, `AttributeType.java` (enum `TEXT/NUMBER/BOOLEAN/DICTIONARY`), `CategoryAttribute.java` (klucz złożony) — pola wg data-model.md `category.*`, `attribute.*`, `category_attribute.*`
- [X] T005 [P] Encje `…/catalog/dictionary/Dictionary.java`, `DictionaryValue.java` — pola wg data-model.md `dictionary.*`, `dictionary_value.*`
- [X] T006 [P] Encje `…/catalog/product/Product.java` (`@Version` na `product.version`, enum `ProductStatus`), `ProductAttributeValue.java` — pola wg data-model.md `product.*`, `product_attribute_value.*`; relacja wartości z produktem bez kaskadowego ładowania (`LAZY`), bez `saveAll`

### Czyste reguły domenowe (jedno miejsce — konstytucja I)

- [X] T007 [P] `…/catalog/product/AttributeValueRules.java`: `isFilled(List<AttributeValue>)` (FR-014) i `Completeness.of(effectiveAttributes, values)` → `(filled, total)` po wymaganych (FR-017) + test jednostkowy `…/test/product/AttributeValueRulesTest.java`: `false`, `0`, `""`, same spacje, `null`, pusta lista, lista samych spacji, wymagany wielowartościowy, kategoria bez wymaganych („0 z 0”)
- [X] T008 [P] `…/catalog/product/Ean13.java`: walidacja 13 cyfr + cyfra kontrolna i wyliczanie cyfry kontrolnej (dla generatora) wg data-model.md `product.ean` + test jednostkowy `…/test/product/Ean13Test.java` (poprawny, błędna cyfra, 12/14 cyfr, litery, zero wiodące)
- [X] T009 [P] `…/catalog/dictionary/DictionaryNormalizer.java`: NFC → trim → zwinięcie białych znaków → `toLowerCase(Locale.ROOT)` (research R7, data-model.md `dictionary_value.normalized_value`) + test jednostkowy `…/test/dictionary/DictionaryNormalizerTest.java` (wielkość liter, spacje, NFC vs NFD, „Łódź” ≠ „Lodz”)

**Checkpoint**: aplikacja startuje na pustym schemacie, `./mvnw test` zielone.
**Commit**: `feat(model): catalog schema, jpa mappings and core domain rules`

---

## Phase 3: User Story 1 — Pełne dane po pierwszym uruchomieniu (P1) 🎯 MVP

**Goal**: pierwszy start w pustym środowisku ładuje pełny wolumen; kolejne starty nic nie zmieniają; w trakcie ładowania front pokazuje komunikat.

**Independent Test**: quickstart.md §1–§4.

- [X] T010 [US1] `…/catalog/generator/GeneratorProperties.java` (`@ConfigurationProperties("catalog.generator")`: `seed`, `products`, `categories`, `attributes`, `dictionaryValues`, `avgValuesPerProduct`) + wartości docelowe w `backend/src/main/resources/application.yml` i małe w `backend/src/test/resources/application.yml` (np. 1 000 produktów)
- [X] T011 [P] [US1] `…/catalog/generator/CategoryTreeGenerator.java`: drzewo w pamięci (~8 korzeni, nierówny branching, głębokość 2–6, ~500 węzłów), `path` `'/1/5/23/'`, `full_name_path`, `is_leaf` (data-model.md `category.path`, `category.full_name_path`, `category.is_leaf`; research R6)
- [X] T012 [P] [US1] `…/catalog/generator/ZipfSampler.java`: losowanie indeksu z rozkładu Zipfa (top 1% ≥ 30% użyć, SC-005) na wspólnym `Random(seed)`
- [X] T013 [US1] `…/catalog/generator/AttributeGenerator.java`: słowniki (kilka, łącznie ~50 tys., unikalne po `DictionaryNormalizer`), ~300 atrybutów wszystkich typów (w tym wielowartościowe i słownikowe współdzielące słownik), przypisania do kategorii (ogólne wyżej, specyficzne niżej, ~10% zaostrzeń, nigdy opcjonalne pod wymaganym — FR-005a) i efektywne atrybuty każdego liścia w pamięci (FR-005)
- [X] T014 [US1] `…/catalog/generator/ProductGenerator.java`: strumień produktów tylko w liściach (rozkład długiego ogona), EAN-13 unikalne przez `Ean13` (część z zerem wiodącym), wartości wg efektywnych atrybutów (~20 średnio; liczby ze skalą ≤ 4 wg data-model.md `product_attribute_value.value_num`), status ~70% ACTIVE z kompletem / ~30% DRAFT (≈80% niekompletnych), `required_filled`/`required_total` liczone przez `Completeness` z T007 (research R5)
- [X] T015 [US1] `…/catalog/generator/CopyWriter.java`: strumieniowy `COPY … FROM STDIN (FORMAT csv)` przez `CopyManager` z poprawnym escapowaniem CSV; bez trzymania wszystkich wierszy w pamięci
- [X] T016 [US1] `…/catalog/generator/V2__GenerateData.java`: `JavaMigration` jako bean Springa (research R3) — kolejność ładowania tabel, logi postępu (`Generator: products 120000/200000`), `setval` sekwencji po załadowaniu; całość w transakcji migracji
- [X] T017 [US1] Migracja `backend/src/main/resources/db/migration/V3__indexes.sql`: indeksy z sekcji „Indeksy / V3” data-model.md + `ANALYZE`
- [X] T018 [P] [US1] `frontend/src/App.tsx`: przy 502/503/504 lub błędzie sieci komunikat „Trwa ładowanie danych…” i ponawianie co ~3 s (contracts/readiness.md)
- [X] T019 [US1] Test integracyjny `…/test/generator/GeneratedDataInvariantsIT.java` na małym zbiorze: zapytania z quickstart.md §3 zwracają 0 wierszy (ACTIVE bez kompletu, niezgodna kompletność, duplikaty słownika, zły EAN, produkt poza liściem, opcjonalne pod wymaganym) + produkty są w statusach ACTIVE i DRAFT
- [X] T020 [US1] Pełne uruchomienie: `docker compose down -v && docker compose up --build` w WSL, zmierzyć czas (SC-001 ≤ 5 min), sprawdzić liczności i rozkład (quickstart.md §2) i idempotencję (§4); wyniki dopisać do `docs/context/readme-notes.md`

**Checkpoint**: MVP — pełne dane w środowisku, niezmienniki potwierdzone testem i na pełnych danych.
**Commit** (dwa): `feat(generator): category tree, attributes and dictionaries` (T010–T013),
`feat(generator): products via COPY in flyway java migration` (T014–T020)

---

## Phase 4: User Story 2 — Produkt aktywny jest zawsze kompletny (P1)

**Goal**: każda zmiana produktu przechodzi przez jedną walidację domenową w transakcji zapisu; niekompletny ACTIVE jest odrzucany z listą brakujących atrybutów.

**Independent Test**: `ProductServiceIT` (T024).

- [ ] T021 [US2] `…/catalog/category/EffectiveAttributesQuery.java` (JdbcTemplate): efektywne atrybuty liścia jednym zapytaniem po prefiksie `category.path` z `bool_or(category_attribute.required)` (data-model.md „Efektywne atrybuty liścia”)
- [ ] T022 [US2] `…/catalog/product/ProductValidator.java` i `ProductValidationException.java` (błędy per pole: kod atrybutu/pole → powód): typ wartości, skala ≤ 4 bez zaokrąglania (data-model.md `product_attribute_value.value_num`), długość tekstu (`product_attribute_value.value_text`), wartość ze słownika atrybutu, atrybut należy do efektywnego zestawu, jednowartościowy ≤ 1, deduplikacja wielowartościowych, niezmiennik ACTIVE (FR-013, FR-015) — korzysta z `AttributeValueRules`
- [ ] T023 [US2] `…/catalog/product/ProductService.java`: `save(ProductCommand)` w jednej `@Transactional` — walidacja (T022), zastąpienie wartości bez N+1 (usunięcie i wstawienie batchem), przeliczenie `product.required_filled`/`product.required_total`, ustawienie `product.modified_at`, podbicie `product.version` także przy zmianie samych wartości (FR-016–FR-018)
- [ ] T024 [US2] Test integracyjny `…/test/product/ProductServiceIT.java`: scenariusze US2 1–6 (kompletność „2 z 3”, `false`/`0` uzupełnione, pusty tekst nie, DRAFT→ACTIVE z kompletem OK, bez kompletu odrzucone z listą brakujących), zmiana samych wartości podbija wersję

**Commit**: `feat(product): single domain validation for product writes with ACTIVE invariant`

---

## Phase 5: User Story 3 — Atrybuty dziedziczone w drzewie (P2)

**Goal**: atrybuty liścia to suma z przodków (z zaostrzaniem); produkt tylko w liściu.

**Independent Test**: scenariusze US3 w `ProductServiceIT`.

- [ ] T025 [US3] W `…/catalog/product/ProductValidator.java`: odrzucenie kategorii z podkategoriami (`category.is_leaf`, FR-011)
- [ ] T026 [US3] W `…/test/product/ProductServiceIT.java`: scenariusze US3 1–3 (dziedziczenie „Autor”+„Seria”, odmowa nie-liścia, „Autor” opcjonalny wyżej i wymagany niżej → raz, wymagany)

**Commit**: `feat(product): leaf-only categories and inherited attributes`

---

## Phase 6: User Story 4 — Słownik bez duplikatów (P2)

**Goal**: dodanie wartości równej po normalizacji zwraca istniejącą pozycję, także przy równoczesnym dodaniu.

**Independent Test**: `DictionaryServiceIT` (T028).

- [ ] T027 [US4] `…/catalog/dictionary/DictionaryService.java`: `addValue(dictionaryId, rawValue)` → `INSERT … ON CONFLICT (dictionary_id, normalized_value) DO NOTHING` + `SELECT` istniejącej; zachowanie pierwszej postaci `dictionary_value.value` (FR-007, FR-008)
- [ ] T028 [US4] Test integracyjny `…/test/dictionary/DictionaryServiceIT.java`: warianty wielkości liter/spacji → ta sama pozycja; wartość widoczna dla dwóch atrybutów tego słownika; dwa wątki dodają naraz → dokładnie jedna pozycja

**Commit**: `feat(dictionary): duplicate-safe value insert with normalization`

---

## Phase 7: User Story 5 — Poprawny i unikalny EAN (P3)

**Goal**: zapis odrzuca zły format, złą cyfrę kontrolną i powtórzony EAN; zera wiodące zachowane.

**Independent Test**: scenariusze US5 w `ProductServiceIT`.

- [ ] T029 [US5] W `…/catalog/product/ProductValidator.java` i `ProductService.java`: walidacja `Ean13` (data-model.md `product.ean`) i zamiana naruszenia unikalności na błąd pola `ean`
- [ ] T030 [US5] W `…/test/product/ProductServiceIT.java`: scenariusze US5 1–3 (błędna cyfra, duplikat, zero wiodące po zapisie i odczycie)

**Commit**: `feat(product): ean-13 validation and uniqueness`

---

## Phase 8: Polish

- [ ] T031 [P] `docs/context/readme-notes.md`: uproszczenia z 001 — brak edycji drzewa/definicji (FR-005a tylko w generatorze), tylko EAN-13, `down -v` po zmianie generatora, front nie odróżnia „ładowanie” od „backend nie działa”, wznawianie ładowania poza zakresem
- [ ] T032 [P] `docs/context/workflow.md`: nazwy komend Spec Kit z myślnikiem (`/speckit-specify` itd.)
- [ ] T033 Walidacja quickstart.md od zera (§1–§5) i aktualizacja wyników w `docs/context/readme-notes.md`

**Commit**: `docs: readme notes and workflow after 001`

---

## Dependencies & Execution Order

- **Setup (T001–T002)** → **Foundational (T003–T009)** → **US1 (T010–T020)** → US2 → US3 → US4 → US5 → Polish.
- US1 zależy od T003 (schemat), T007 (kompletność), T008 (EAN), T009 (normalizacja).
- US2 zależy od fundamentów; nie zależy od generatora (testy budują własne małe dane).
- US3 i US5 rozszerzają `ProductValidator`/`ProductServiceIT` z US2 → po US2, sekwencyjnie (te same pliki).
- US4 zależy tylko od fundamentów — może iść równolegle z US2.

## Parallel Opportunities

- Fundamenty: T004, T005, T006 (różne pakiety) oraz T007, T008, T009 (czyste klasy + testy).
- US1: T011, T012 i T018 (front) równolegle; T013 → T014 → T015 → T016 sekwencyjnie.
- Po fundamentach: US4 (T027–T028) równolegle z US2.

```text
Task: "T007 AttributeValueRules + test"
Task: "T008 Ean13 + test"
Task: "T009 DictionaryNormalizer + test"
```

## Implementation Strategy

1. Setup + Fundamenty → aplikacja na pustym schemacie, reguły przetestowane jednostkowo.
2. **US1 (MVP)** → pełne dane w środowisku; od tego momentu można zaczynać spec 002 (lista).
3. US2 → ścieżka zapisu z niezmiennikiem (potrzebna w 003 i 004).
4. US3–US5 → domknięcie reguł zapisu.
5. Polish → notatki do README, walidacja od zera.

Po każdej porcji: review Pawła, `./mvnw test` w WSL, commit z proponowanym komunikatem.
