---

description: "Lista zadań dla 003 — formularz produktu"
---

# Tasks: Formularz produktu

**Input**: `specs/003-product-form/` — plan.md, spec.md, research.md, data-model.md, contracts/api.md,
quickstart.md

**Tests**: tam, gdzie ryzyko (konstytucja IV): konflikt wersji (w tym wyścig), ACTIVE i zmiana kategorii,
słownik z formularza — `ProductApiIT` (MockMvc + Testcontainers); reguły formularza (kompletność, liczby,
payload, podgląd usuwanych wartości) — Vitest. Backend w WSL: `./mvnw test`; front: `npm test`.

**Organization**: API odczytu i zapisu w fundamentach (wszystkie historie z niego korzystają), potem historie
w kolejności priorytetów; `ProductFormPage` rośnie historia po historii (sekwencyjnie). Commit po każdej porcji.

## Format: `[ID] [P?] [Story] Opis`

`…/catalog/` = `backend/src/main/java/com/pawelec97/catalog/`, `…/test/` = `backend/src/test/java/com/pawelec97/catalog/`.

---

## Phase 1: Setup

- [ ] T001 [P] Zależności frontu w `frontend/package.json`: `react-hook-form`, `zod`, `@hookform/resolvers`
- [ ] T002 [P] `frontend/src/main.tsx`: przejście z `BrowserRouter` na `createBrowserRouter` (research R9) — trasy `/` (lista), `/products/new`, `/products/:id` (na razie szkielet `ProductFormPage`); lista działa bez zmian

**Commit**: `chore(form): form libraries and data router`

---

## Phase 2: Foundational — API formularza i reguły frontu

- [ ] T003 W `…/catalog/ApiExceptionHandler.java`: `ObjectOptimisticLockingFailureException` → `409` ProblemDetail (contracts/api.md), `ResponseStatusException` 404 → ProblemDetail
- [ ] T004 [P] W `…/catalog/category/EffectiveAttributesQuery.java`: nazwa atrybutu i kolejność pól (wymagane, potem opcjonalne, po nazwie — data-model.md „Definicja pola”); `GET /api/categories/{id}/attributes` w `…/catalog/category/CategoryController.java` (404 dla nieistniejącej)
- [ ] T005 [P] `…/catalog/product/ProductDetailsQuery.java`: odczyt produktu (JOIN kategoria) i wartości z etykietami słownika — 2 zapytania (research R3, data-model.md „Produkt do formularza”; liczby jako tekst dziesiętny)
- [ ] T006 `…/catalog/product/ProductController.java`: `GET /api/products/{id}` (404), `POST /api/products` (201), `PUT /api/products/{id}` (200, `version` w treści — D1) → `ProductService.save`; mapowanie `ProductSaveRequest` ↔ `ProductCommand` (data-model.md „Żądanie zapisu”), odpowiedź = `ProductDetails` po zapisie
- [ ] T007 Test `…/test/product/ProductApiIT.java` (MockMvc, własne dane od id 950 000): odczyt z etykietami słownika i liczbą jako tekst; utworzenie i edycja; `400` z `errors` per pole (ACTIVE bez kompletu, zły EAN, duplikat EAN); `409` przy nieaktualnej wersji z treścią ProblemDetail; `404` dla nieistniejącego produktu
- [ ] T008 [P] `frontend/src/productForm.ts`: `isFilled` i kompletność (ta sama reguła co `AttributeValueRules`), `parseDecimal` (przecinek/kropka, ≤ 4 miejsca, ≤ 15 cyfr części całkowitej), `buildPayload` (tylko atrybuty bieżącej kategorii, bez pustych wartości, liczby jako tekst), `removedOnCategoryChange` (data-model.md „Podgląd zmiany kategorii”) + typy z contracts/api.md w `frontend/src/api.ts`
- [ ] T009 [P] Test `frontend/src/productForm.test.ts`: przypadki `isFilled` jak w `AttributeValueRulesTest` (w tym U+00A0), kompletność z wymaganymi/opcjonalnymi, liczby („12,5”, „1,23456”, „abc”, 16 cyfr), payload pomija atrybuty spoza kategorii i puste, lista usuwanych wartości

**Checkpoint**: API odczytu/zapisu działa (test), reguły frontu przetestowane.
**Commit**: `feat(form): product read and save api with conflict handling` (+ reguły frontu w tym samym albo osobnym `feat(form): form rules`)

---

## Phase 3: US1 — Edycja produktu z atrybutami kategorii (P1) 🎯 MVP

**Goal**: z listy do formularza; pola wg typów, wymagane oznaczone, kompletność na żywo, zapis, błędy przy polach.
**Independent Test**: quickstart.md §1.

- [ ] T010 [US1] `frontend/src/AttributeField.tsx`: pole wg `AttributeField.type` — `TextInput`, pole liczbowe jako tekst (przecinek/kropka), `Switch`/`SegmentedControl` tak/nie, słownikowe `Select` z podpowiedziami z `GET /api/attributes/{id}/values` (etykieta wybranej wartości z odczytu produktu); wielowartościowe — lista wartości z dodawaniem/usuwaniem (`useFieldArray` lub `MultiSelect` dla słownikowych); oznaczenie wymaganych
- [ ] T011 [US1] `frontend/src/ProductFormPage.tsx` (tryb edycji): pobranie produktu i definicji pól kategorii, React Hook Form + dynamiczny schemat zod (format + wymagane przy ACTIVE — Clarifications Q3, FR-007a), kompletność na żywo z `productForm.ts`, zapis `PUT` z `version`, potwierdzenie „Zapisano” i odświeżenie stanu (nowa wersja), błędy `400` → `setError` na właściwych polach (FR-008)
- [ ] T012 [US1] W `frontend/src/ProductListPage.tsx`: klik w wiersz → `/products/:id`; przycisk „Wróć do listy” w formularzu przez historię (filtry listy zachowane — FR-001)

**Commit**: `feat(form): edit product with dynamic attribute fields`

---

## Phase 4: US2 — Nowy produkt (P1)

**Goal**: „Nowy produkt” → wybór liścia → pola kategorii → zapis; adres edycji po utworzeniu.
**Independent Test**: quickstart.md §2.

- [ ] T013 [US2] W `ProductFormPage.tsx`: tryb nowego produktu (`/products/new`), wybór kategorii tylko spośród liści (wyszukiwalny `Select` jak na liście), `POST`, po sukcesie `navigate(replace)` na `/products/:id` (FR-009); przycisk „Nowy produkt” w `ProductListPage.tsx`

**Commit**: `feat(form): create new product`

---

## Phase 5: US3 — Równoczesna edycja (P1)

**Goal**: konflikt bez utraty danych (Clarifications Q1).
**Independent Test**: quickstart.md §3; wyścig w `ProductApiIT`.

- [ ] T014 [US3] W `ProductFormPage.tsx`: `409` → `Alert` „Produkt został zmieniony w międzyczasie”, wpisane dane zostają, zapis zablokowany do wczytania aktualnej wersji; „Wczytaj aktualną wersję” z potwierdzeniem (`Modal`) → reset formularza danymi z serwera (FR-014/015)
- [ ] T015 [US3] W `ProductApiIT.java`: dwa równoczesne `PUT` z tą samą wersją (dwa wątki, `CountDownLatch`) → dokładnie jeden `200` i jeden `409`; produkt ma dane zwycięzcy (`@Version` przy wyścigu)

**Commit**: `feat(form): concurrent edit conflict without data loss`

---

## Phase 6: US4 — Zmiana kategorii (P2)

**Goal**: podgląd usuwanych wartości, powrót przywraca, ACTIVE wymaga kompletu nowej kategorii (decyzje 4 i 5).
**Independent Test**: quickstart.md §4.

- [ ] T016 [US4] W `ProductFormPage.tsx`: zmiana kategorii (tylko liście) → pobranie definicji nowej kategorii, pola nowej kategorii z wartościami wspólnych atrybutów, `Alert` „Zostaną usunięte przy zapisie: …” z `removedOnCategoryChange`; wartości spoza kategorii zostają w stanie (powrót przywraca); zapis wysyła tylko atrybuty bieżącej kategorii (`buildPayload`)
- [ ] T017 [US4] W `ProductApiIT.java`: zmiana kategorii usuwa wartości spoza nowej kategorii (wspólne zostają); ACTIVE bez kompletu nowej kategorii → `400` z błędem pola; ten sam zapis z `DRAFT` → `200`; wysłanie atrybutu spoza nowej kategorii → `400 ATTRIBUTE_NOT_IN_CATEGORY`

**Commit**: `feat(form): category change with removed values preview`

---

## Phase 7: US5 — Dodanie wartości słownika (P2)

**Goal**: brakująca wartość dodana z formularza, bez duplikatów (Clarifications Q2).
**Independent Test**: quickstart.md §5.

- [ ] T018 [US5] W `…/catalog/attribute/AttributeController.java`: `POST /api/attributes/{id}/values` → `DictionaryService.addValue` dla słownika atrybutu; `201` nowa / `200` istniejąca, `{id, value, created}`; `400` pusta/za długa/nie słownikowy, `404` atrybut (contracts/api.md)
- [ ] T019 [US5] W `ProductApiIT.java`: dodanie nowej wartości (`201`), wariantu istniejącej po normalizacji (`200`, ta sama pozycja, postać z pierwszego dodania)
- [ ] T020 [US5] W `frontend/src/AttributeField.tsx`: opcja „Dodaj „…”” przy braku dokładnego dopasowania → `POST` → wybór zwróconej wartości (nowej lub istniejącej) i odświeżenie podpowiedzi

**Commit**: `feat(form): add dictionary value from the form`

---

## Phase 8: Polish

- [ ] T021 W `ProductFormPage.tsx`: ostrzeżenie o niezapisanych zmianach — `useBlocker` (nawigacja w aplikacji) + `beforeunload` (zamknięcie karty) (FR-010, research R9); nieistniejący produkt → komunikat i powrót do listy
- [ ] T022 [P] `docs/context/readme-notes.md`: uproszczenia 003 — konflikt bez scalania i podglądu różnic, nieużywane wartości słownika zostają, brak historii zmian i usuwania, kto zmienił produkt (brak logowania)
- [ ] T023 Walidacja quickstart.md §1–§7 na pełnych danych (czasy SC-001–004) + wpis do `readme-notes.md`

**Commit**: `feat(form): unsaved changes guard` + `docs: readme notes after 003`

---

## Dependencies & Execution Order

- Setup → Foundational (API + reguły) → US1 → US2 → US3 → US4 → US5 → Polish.
- US1–US5 rozbudowują `ProductFormPage.tsx` / `AttributeField.tsx` / `ProductApiIT.java` → sekwencyjnie.
- T018 (endpoint słownika) niezależny od frontu US1–US4 — można zrobić wcześniej równolegle.

## Parallel Opportunities

- T001 i T002; T004 i T005 (różne pakiety); T008–T009 (front) równolegle z T003–T007 (backend).
- T018–T019 (backend słownika) równolegle z dowolną historią frontu.

## Implementation Strategy

1. Setup + Foundational → API z testem konfliktu i reguły frontu z testami.
2. US1 (MVP) → edycja produktu z listy.
3. US2, US3 → zakładanie i bezpieczna równoczesna edycja (wymagania wprost).
4. US4, US5 → zmiana kategorii i słownik.
5. Polish → niezapisane zmiany, README, walidacja.
