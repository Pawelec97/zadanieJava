---

description: "Lista zadań dla 002 — lista produktów"
---

# Tasks: Lista produktów

**Input**: `specs/002-product-list/` — plan.md, spec.md, research.md, data-model.md, contracts/api.md,
quickstart.md

**Tests**: tylko tam, gdzie ryzyko (konstytucja IV): poprawność filtrów i stabilność stron
(`ProductListQueryIT`), parametry URL z fallbackiem (Vitest). Backend w WSL:
`cd /mnt/d/zadanieJava/backend && ./mvnw test`; front: `cd frontend && npm test`.

**Organization**: `ProductListQuery` i `ProductListPage` rosną historia po historii (te same pliki →
sekwencyjnie). Kolejność: US1 (tabela) → US6 (stan w URL — fundament dla filtrów) → US2 → US3 → US5
→ US4 → pomiary. Każda porcja kończy się działającą wersją i commitem.

## Format: `[ID] [P?] [Story] Opis`

Pakiet backendu `backend/src/main/java/com/pawelec97/catalog/` skracany jako `…/catalog/`,
testy `backend/src/test/java/com/pawelec97/catalog/` jako `…/test/`.

---

## Phase 1: Setup

- [X] T001 [P] Zależności frontu w `frontend/package.json`: `@mantine/core`, `@mantine/hooks` (bez `@mantine/dates` — daty formatujemy przez `Intl`), `@tanstack/react-query`, `react-router`, dev: `vitest`, `postcss-preset-mantine`, `postcss-simple-vars`; skrypt `test`; `frontend/postcss.config.cjs` wg dokumentacji Mantine
- [X] T002 [P] `…/catalog/ApiExceptionHandler.java` (`@RestControllerAdvice`): `ListParametersException` i `ProductValidationException` → `400` `ProblemDetail` z właściwością `errors` (mapa pole → kod), zgodnie z contracts/api.md

**Commit**: `chore: frontend deps and problem-detail error handling`

---

## Phase 2: Foundational

- [X] T003 Migracja `backend/src/main/resources/db/migration/V4__list_indexes.sql`: `pg_trgm` i indeksy z data-model.md „Migracja V4” (`product.name` GIN trigram, `product(name, id)`, `product(modified_at, id)`) + `ANALYZE product`
- [X] T004 `frontend/src/main.tsx`: `MantineProvider`, `QueryClientProvider`, `BrowserRouter` z trasą `/` → `ProductListPage`; `frontend/src/api.ts`: `fetchJson` (rzuca błąd z `ProblemDetail`), typy z contracts/api.md; usunięcie `App.tsx` (komunikat ładowania przenosi się do `ProductListPage` — contracts/readiness.md z 001 nadal obowiązuje)

**Checkpoint**: aplikacja startuje z `V4`, front renderuje pustą stronę z Mantine.
**Commit**: `feat(list): list indexes and frontend shell`

---

## Phase 3: US1 — Przeglądanie katalogu stronami (P1) 🎯 MVP

**Goal**: tabela 6 kolumn, łączna liczba, strony z numerami, domyślnie od ostatnio zmodyfikowanych.
**Independent Test**: quickstart.md §1; `ProductListQueryIT` — strony bez powtórzeń.

- [X] T005 [US1] `…/catalog/product/ProductListCriteria.java`: rekord kryteriów wg data-model.md „Kryteria listy” — na tym etapie `sort`, `dir`, `page`, `size` z walidacją (`size` ∈ {25, 50, 100}, `page` ≥ 1) i `ListParametersException` z mapą błędów
- [X] T006 [US1] `…/catalog/product/ProductListQuery.java` (`NamedParameterJdbcTemplate`): SQL strony (`product` JOIN `category` po `full_name_path`, `ORDER BY modified_at DESC, id DESC`, `LIMIT/OFFSET`) i osobny `count(*)`; zwraca `ProductListPage(items, page, size, total)` z wierszami wg data-model.md „Wiersz listy”
- [X] T007 [US1] `…/catalog/product/ProductListController.java`: `GET /api/products` → kryteria → zapytanie (contracts/api.md)
- [X] T008 [US1] Test `…/test/product/ProductListQueryIT.java` na własnych danych (id od 920 000, sprzątanie): przejście przez wszystkie strony daje każdy produkt dokładnie raz, `total` = liczba wierszy, produkty z identycznym `modified_at` w stałej kolejności `id`
- [X] T009 [US1] `frontend/src/ProductListPage.tsx`: tabela Mantine (nazwa, EAN, ścieżka, status jako `Badge`, kompletność „7/9”, data `Intl.DateTimeFormat('pl-PL')`), `Pagination` + łączna liczba, komunikat „Brak produktów…”, stan ładowania z 001 („Trwa ładowanie danych…” przy 502/503/504)

**Commit**: `feat(list): paginated product list api and table`

---

## Phase 4: US6 — Widok w linku (P1)

**Goal**: cały stan w adresie; odświeżenie i link odtwarzają widok; łagodny fallback.
**Independent Test**: quickstart.md §3; Vitest `listParams.test.ts`.

- [X] T010 [US6] `frontend/src/listParams.ts`: `parseListParams(URLSearchParams, context)` → kryteria z pominięciem nieprawidłowych wartości (nieznany `sort`/`dir`/`size`, `page` < 1, nieliczbowe id) i lista ostrzeżeń; `toSearchParams(kryteria)` bez wartości domyślnych (krótkie linki); zmiana filtra/sortowania zeruje stronę (FR-016)
- [X] T011 [US6] Test `frontend/src/listParams.test.ts`: round-trip wszystkich parametrów z contracts/api.md, fallback dla błędnych wartości, wartości domyślne nie trafiają do linku, reset strony przy zmianie filtra
- [X] T012 [US6] W `frontend/src/ProductListPage.tsx`: stan wyłącznie z `useSearchParams`; strona poza zakresem → `replace` na ostatnią stronę; ostrzeżenia z `parseListParams` jako `Alert` do zamknięcia

**Commit**: `feat(list): list state in url with lenient fallback`

---

## Phase 5: US2 — Wyszukiwanie po nazwie lub EAN (P1)

**Goal**: fraza w dowolnym miejscu nazwy (≥ 3 znaki), EAN dokładny (13 cyfr), prefiks EAN (7–12).
**Independent Test**: scenariusze US2 w `ProductListQueryIT`.

- [X] T013 [US2] W `ProductListCriteria.java` i `ProductListQuery.java`: parametr `q` wg data-model.md „Kryteria listy” (`q`) i research R2–R3 — `ILIKE` z escapowaniem `%`, `_`, `\`; 13 cyfr → `ean =`; 7–12 cyfr → zakres `[prefiks, prefiks+1)`; < 3 znaki → `MIN_LENGTH_3`; > 13 cyfr → `EAN_TOO_LONG`
- [X] T014 [US2] W `ProductListQueryIT.java`: fragment w środku słowa, wielkość liter, `%`/`_` we frazie traktowane dosłownie, EAN dokładny, prefiks 7 cyfr (w tym z cyfrą 9 na końcu prefiksu), 5 cyfr jako fraza nazwy
- [X] T015 [US2] W `ProductListPage.tsx`: pole wyszukiwania, debounce ~300 ms, zapis do URL przez `replace` (FR-015), podpowiedź przy 1–2 znakach

**Commit**: `feat(list): name fragment and ean search`

---

## Phase 6: US3 — Kategoria z poddrzewem i status (P1)

**Goal**: filtr kategorii obejmuje poddrzewo; filtr statusu; łączenie AND.
**Independent Test**: scenariusze US3 w `ProductListQueryIT`.

- [X] T016 [US3] `…/catalog/category/CategoryController.java`: `GET /api/categories` (data-model.md „Kategoria do filtra”), jedno zapytanie posortowane po `category.full_name_path`
- [X] T017 [US3] W `ProductListCriteria.java` i `ProductListQuery.java`: `categoryId` (istnienie → inaczej `NOT_FOUND`) jako `category_id IN (SELECT id FROM category WHERE path LIKE :path || '%')` (research R4) i `status`
- [X] T018 [US3] W `ProductListQueryIT.java`: kategoria pośrednia zwraca produkty z liści pod nią i nie spoza niej, liść tylko swoje, prefiks ścieżki nie łapie „rodzeństwa” (`/9/` vs `/90/`), status + kategoria
- [X] T019 [US3] W `ProductListPage.tsx`: wyszukiwalny `Select` kategorii z pełnymi ścieżkami (TanStack Query, `staleTime: Infinity`), `SegmentedControl` statusu (wszystkie/DRAFT/ACTIVE); nieznany `categoryId` z linku → pominięty z ostrzeżeniem

**Commit**: `feat(list): category subtree and status filters`

---

## Phase 7: US5 — Sortowanie (P2)

**Goal**: nazwa / data, oba kierunki, zawsze z `id` jako tiebreakerem.
**Independent Test**: scenariusze US5 w `ProductListQueryIT`.

- [ ] T020 [US5] W `ProductListCriteria.java` i `ProductListQuery.java`: `sort` ∈ {`modifiedAt`, `name`} i `dir` z enuma → `ORDER BY <kolumna> <kier>, p.id <kier>` (research R6); domyślny kierunek wg data-model.md
- [ ] T021 [US5] W `ProductListQueryIT.java`: sortowanie po nazwie w obu kierunkach; kilka produktów o identycznej nazwie przechodzi przez strony bez powtórzeń i braków (SC-004)
- [ ] T022 [US5] W `ProductListPage.tsx`: klikalne nagłówki „Nazwa” i „Zmodyfikowano” ze strzałką kierunku; zmiana sortowania → strona 1

**Commit**: `feat(list): sorting by name and modification date`

---

## Phase 8: US4 — Filtr po wartości słownikowej (P2)

**Goal**: wybór atrybutu słownikowego, podpowiedzi z dużego słownika, filtr bez duplikatów wierszy.
**Independent Test**: scenariusze US4 w `ProductListQueryIT` + ręcznie podpowiedzi (quickstart §2).

- [ ] T023 [US4] `…/catalog/attribute/AttributeController.java`: `GET /api/attributes?type=DICTIONARY` i `GET /api/attributes/{id}/values?q=&limit=` (research R9, contracts/api.md; fraza przez `DictionaryNormalizer`, ≥ 2 znaki, ≤ 20 wyników, najpierw prefiks)
- [ ] T024 [US4] W `ProductListCriteria.java` i `ProductListQuery.java`: `attributeId` + `valueId` (oba albo żaden; atrybut słownikowy; wartość z jego słownika) jako `EXISTS` po `product_attribute_value` (research R5)
- [ ] T025 [US4] W `ProductListQueryIT.java`: produkt z wartością w atrybucie wielowartościowym pojawia się raz; ta sama wartość w innym atrybucie tego słownika nie pasuje; łączenie z kategorią; błędy `VALUE_NOT_IN_DICTIONARY` i `ATTRIBUTE_AND_VALUE_REQUIRED_TOGETHER`
- [ ] T026 [US4] W `ProductListPage.tsx`: `Select` atrybutu słownikowego + `Autocomplete`/`Select` z wyszukiwaniem po API (debounce, anulowanie starych zapytań przez TanStack Query, etykieta wybranej wartości odtwarzana z linku)

**Commit**: `feat(list): dictionary value filter with autocomplete`

---

## Phase 9: Wydajność na pełnych danych (SC-001–SC-003, SC-006)

- [ ] T027 `docs/context/explain/002-list.sql`: zapytania strony i licznika dla 8 przypadków z research R8 (z konkretnymi id z pełnych danych) + podpowiedzi słownika; `EXPLAIN (ANALYZE, BUFFERS)` na pełnych danych w compose
- [ ] T028 Wyniki (czas strony, licznika, kształt planu) do `docs/context/readme-notes.md`; każdy przypadek ponad próg → osobny commit `perf(list): …` z planem przed i po (nowy indeks w kolejnej migracji albo zmiana zapytania)

**Commit**: `docs(list): explain analyze of list queries on full data` (+ ewentualne `perf(list): …`)

---

## Phase 10: Polish

- [ ] T029 [P] `docs/context/readme-notes.md`: uproszczenia z 002 — kolacja ICU `pl` do sortowania, licznik szacowany przy większym wolumenie, wiele par słownikowych, drzewo kategorii zamiast listy, głębokie strony OFFSET vs keyset, Elasticsearch dla odmiany/literówek
- [ ] T030 Walidacja quickstart.md §1–§5 od zera (`docker compose down -v && up --build`)

**Commit**: `docs: readme notes after 002`

---

## Dependencies & Execution Order

- Setup → Foundational → US1 → US6 → US2 → US3 → US5 → US4 → Wydajność → Polish.
- US2, US3, US5, US4 modyfikują te same pliki (`ProductListCriteria`, `ProductListQuery`,
  `ProductListQueryIT`, `ProductListPage`) → sekwencyjnie.
- US6 przed filtrami: każdy filtr od razu zapisuje się w URL.
- Wydajność po wszystkich filtrach: mierzymy finalne zapytanie.

## Parallel Opportunities

- T001 i T002 (front vs backend).
- W każdej historii: zmiany backendu (Criteria/Query/IT) i frontu (`ProductListPage`) są w różnych
  plikach — można robić równolegle, jeśli kontrakt API jest ustalony (contracts/api.md).
- T016 (`CategoryController`) i T023 (`AttributeController`) niezależne od siebie.

## Implementation Strategy

1. Setup + Foundational → pusty front na Mantine, indeksy w bazie.
2. US1 (MVP) → przeglądanie 200 tys. produktów stronami.
3. US6 → link i odświeżenie; od teraz każdy filtr „za darmo” trafia do URL.
4. US2, US3, US5, US4 → kolejne filtry i sortowanie.
5. Pomiary → README z `EXPLAIN`, ewentualne `perf`.
