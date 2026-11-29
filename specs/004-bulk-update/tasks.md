---

description: "Lista zadań dla 004 — zmiana masowa"
---

# Tasks: Zmiana masowa

**Input**: `specs/004-bulk-update/` — plan.md, spec.md, research.md, data-model.md, contracts/api.md,
quickstart.md

**Tests**: tam, gdzie ryzyko (konstytucja IV — „zmiana masowa” wprost): reguły per produkt (mieszane kategorie,
ACTIVE/DRAFT, wyczyszczenie, zastąpienie), snapshot, liczniki, restart, walidacja definicji — `BulkJobIT`
(MockMvc + Testcontainers, poller wyłączony, przebieg wołany bezpośrednio). Front bez nowej logiki do testu
jednostkowego. Backend w WSL: `./mvnw test`; front: `npm test`.

**Organization**: tabele, snapshot i przetwarzanie jednego produktu w fundamentach (US1 i US2 to ta sama ścieżka
backendu — różnią się danymi testu), potem historie w kolejności priorytetów. Commit po każdej porcji.

## Format: `[ID] [P?] [Story] Opis`

`…/catalog/` = `backend/src/main/java/com/pawelec97/catalog/`, `…/test/` = `backend/src/test/java/com/pawelec97/catalog/`.

---

## Phase 1: Setup

- [X] T001 Migracja `backend/src/main/resources/db/migration/V5__bulk_jobs.sql`: `bulk_job_seq`, `bulk_job` (data-model.md `bulk_job.status`, `bulk_job.selection`, CHECK „dokładnie jedna wartość przy `bulk_job.clear_value = false`, żadna przy `true`”, CHECK `bulk_job.processed`, FK `bulk_job.attribute_id`, `bulk_job.dict_value_id`), `bulk_job_item` (PK, FK z `ON DELETE CASCADE`, `bulk_job_item.result`, `bulk_job_item.reason` — data-model.md), indeks `(job_id, result, reason)`
- [X] T002 [P] Właściwość `catalog.bulk.poller.enabled` (domyślnie `true`, w testach `false`) i `@EnableScheduling` w `…/catalog/CatalogApplication.java` (research R3)

**Commit**: `feat(bulk): bulk job tables`

---

## Phase 2: Foundational — definicja, snapshot, przetwarzanie produktu

**⚠️** US1 i US2 korzystają z tej samej ścieżki; front (US1, US3) potrzebuje API z tej fazy.

- [X] T003 [P] W `…/catalog/product/ProductListQuery.java`: wydzielenie budowy WHERE do publicznej metody (np. `Where where(ProductListCriteria, MapSqlParameterSource)` zwracającej fragment SQL na aliasie `p`) — lista działa bez zmian (`ProductListQueryIT` zielony) (research R2)
- [X] T004 [P] W `…/catalog/product/ProductValidator.java`: publiczne `checkValue` dla definicji atrybutu (typ, długość, liczba, słownik) bez zmiany zachowania walidacji produktu; klasa lub metoda dostępna z pakietu `bulk` (research R5)
- [X] T005 [P] W `…/catalog/attribute/AttributeController.java`: `GET /api/attributes` bez `type` → wszystkie atrybuty `[{ id, code, name, type, multiValue, dictionaryId }]`; `?type=DICTIONARY` jak dotąd (contracts/api.md; lista 002 wysyła `type` jawnie)
- [X] T006 `…/catalog/bulk/BulkJobService.java` + `…/catalog/bulk/BulkJobController.java`: `POST /api/bulk-jobs` — walidacja definicji (`attributeId` `NOT_FOUND`; `value` przez `checkValue`, `REQUIRED` gdy brak wartości i brak `clear`; `selection` `REQUIRED`/`EMPTY`; błędy kryteriów listy przez `ProductListCriteria.from` + parsowanie `filter` jako query string) → w jednej transakcji `INSERT bulk_job` (`PENDING`) i snapshot `INSERT … SELECT` (filtr: WHERE z T003; ręczny: `unnest(:ids)` z `EXISTS product`), `bulk_job.total` = liczba wstawionych → `202 { id, status, total }` (research R1, R2; data-model.md `bulk_job.selection`, `bulk_job.filter_query`, `bulk_job.total`)
- [X] T007 `…/catalog/bulk/BulkProductUpdater.java`: jeden produkt w `TransactionTemplate` `REQUIRES_NEW` — `ProductDetailsQuery` → `ProductCommand` z bieżącą wersją i podmienionymi wartościami atrybutu (zastąp; „wyczyść” = pusta lista) → `ProductService.save`; atrybut spoza efektywnych atrybutów kategorii (`EffectiveAttributesQuery`) → `SKIPPED ATTRIBUTE_NOT_IN_CATEGORY` bez zapisu; `ProductValidationException` → `SKIPPED` z kodem błędu pola atrybutu (inaczej pierwszym kodem); konflikt wersji → jedno ponowienie od odczytu, potem `FAILED CONCURRENT_MODIFICATION`; inny wyjątek → `FAILED UNEXPECTED` + log (research R4; data-model.md `bulk_job_item.result`, `bulk_job_item.reason`)
- [X] T008 `…/catalog/bulk/BulkJobWorker.java`: `runOnce()` — podjęcie najstarszego `PENDING` (`UPDATE … FOR UPDATE SKIP LOCKED RETURNING`, `started_at`), partie po 500 nieprzetworzonych pozycji (`result IS NULL ORDER BY product_id`), wyniki partii `batchUpdate` + liczniki `bulk_job` w jednej krótkiej transakcji, na końcu `DONE` + `finished_at`; `@Scheduled(fixedDelay = 1 s)` warunkowo (T002); po starcie aplikacji `RUNNING → INTERRUPTED` (research R3, R4; data-model.md „Przejścia statusu”, `bulk_job.processed`)
- [X] T009 W `BulkJobController.java`: `GET /api/bulk-jobs/{id}` — liczniki, atrybut z nazwą, wartość z etykietą słownika, powody `GROUP BY result, reason` + do 5 przykładów `{id, name}` na powód (404 — ProblemDetail); `GET /api/bulk-jobs?limit=5` — ostatnie operacje (research R6, data-model.md „Raport”, contracts/api.md)

**Checkpoint**: operacja przez API od startu do raportu (ręcznie: `curl` + `runOnce` przez poller).
**Commit**: `feat(bulk): bulk job api with snapshot and per product processing`

---

## Phase 3: US1 — Wszystkie produkty z filtra (P1) 🎯 MVP

**Goal**: filtr → „Zaznacz wszystkie spełniające filtry (N)” → atrybut i wartość → podsumowanie → start → status z postępem → raport.
**Independent Test**: quickstart.md §1; snapshot w `BulkJobIT`.

- [X] T010 [US1] Test `…/test/bulk/BulkJobIT.java` (własne dane od id 960 000, `runOnce` bezpośrednio): operacja z filtrem zmienia produkty (nowa wartość, wersja i `modified_at` rosną), suma liczników = `total`; produkt dodany po starcie nie jest objęty (snapshot); `400` dla nieistniejącego atrybutu, wartości złego typu, wartości spoza słownika, pustego zbioru; `GET` raportu z powodami; wpis `RUNNING` → `INTERRUPTED` po wywołaniu obsługi startu
- [X] T011 [P] [US1] Typy z contracts/api.md w `frontend/src/api.ts` (`BulkJobRequest`, `BulkJobAccepted`, `BulkJobReport`, `BulkJobSummary`, `AttributeDefinition`)
- [ ] T012 [US1] `frontend/src/BulkUpdateModal.tsx`: atrybut (wyszukiwalny `Select` z `GET /api/attributes`), wartość wg typu (tekst / liczba jako tekst z `parseDecimal` / tak-nie / słownik z podpowiedziami jak w `AttributeField.tsx`) albo „Wyczyść wartość”, podsumowanie „Ustawisz X = Y dla N produktów”, `POST /api/bulk-jobs`, błędy `400` przy polach, po `202` → `navigate('/bulk-jobs/:id')` (FR-003/004/005)
- [ ] T013 [US1] W `frontend/src/ProductListPage.tsx`: tryb „wszystkie spełniające filtry (N)” (przycisk przy liczniku wyników) i przycisk „Zmiana masowa” otwierający `BulkUpdateModal` z `selection.filter` = bieżące parametry listy bez strony/sortowania (FR-001)
- [ ] T014 [US1] `frontend/src/BulkJobPage.tsx` + trasa `/bulk-jobs/:id` w `frontend/src/main.tsx`: status, pasek postępu `processed/total`, liczniki, odpytywanie co 2 s do `DONE`/`INTERRUPTED` (`refetchInterval`), raport: zmienione / pominięte per powód / nieudane z przykładami (linki do `/products/:id`), czytelne etykiety powodów (FR-014/015)

**Commit**: `feat(bulk): bulk update for all filtered products with status page`

---

## Phase 4: US2 — Reguły produktu w zmianie masowej (P1)

**Goal**: pominięcia z powodem, częściowy sukces, niezmiennik ACTIVE zachowany.
**Independent Test**: quickstart.md §2; `BulkJobIT`.

- [X] T015 [US2] W `BulkJobIT.java`: zbiór mieszany (dwie kategorie, z atrybutem i bez; ACTIVE i DRAFT) — ustawienie → `SKIPPED ATTRIBUTE_NOT_IN_CATEGORY` dla kategorii bez atrybutu; wyczyszczenie wymaganego → `SKIPPED REQUIRED_FOR_ACTIVE` dla ACTIVE (wartość i status bez zmian), DRAFT wyczyszczone; wielowartościowy [a, b] → wyłącznie [c]; DRAFT uzupełniony ostatnim wymaganym → `required_filled` = `required_total`, status bez zmian; liczniki powodów = faktyczne przypadki; po operacji 0 ACTIVE bez kompletu (zapytanie niezmiennika); formularz z wersją sprzed operacji → `409`
- [X] T016 [US2] Poprawki w `BulkProductUpdater.java` wynikłe z T015 (jeśli są) — reguły tylko przez `ProductService.save` / `ProductValidator`, bez własnych reguł produktu w `bulk`

**Commit**: `feat(bulk): product rules in bulk update with skip reasons` (lub `test(bulk): …`, jeśli T016 pusty)

---

## Phase 5: US3 — Ręczne zaznaczenie (P2)

**Goal**: checkboxy w wierszach między stronami i sortowaniami; zmiana filtra czyści z informacją.
**Independent Test**: quickstart.md §3.

- [ ] T017 [US3] W `frontend/src/ProductListPage.tsx`: kolumna checkboxów (zaznacz wiersz / zaznacz stronę), zbiór id w stanie strony — zostaje przy zmianie strony, rozmiaru i sortowania; zmiana filtrów (fraza, kategoria, status, filtr słownikowy) czyści zaznaczenie z powiadomieniem „Wyczyszczono zaznaczenie N produktów”; przycisk „Zmiana masowa (N)” nieaktywny bez zaznaczenia; `BulkUpdateModal` z `selection.productIds` (FR-001/002, Clarifications Q3)
- [X] T018 [US3] W `BulkJobIT.java`: `selection.productIds` z 3 id (+ jedno nieistniejące) → `total = 3`, zmienione dokładnie te produkty

**Commit**: `feat(bulk): manual product selection across pages`

---

## Phase 6: US4 — Praca innych w trakcie (P2)

**Goal**: lista i formularz odpowiadają normalnie; kolizja nie nadpisuje po cichu.
**Independent Test**: quickstart.md §4–§5.

- [ ] T019 [US4] W `frontend/src/ProductListPage.tsx`: link „Ostatnie operacje” (`GET /api/bulk-jobs?limit=5`, status i postęp) do `/bulk-jobs/:id` (FR-016)
- [ ] T020 [US4] Pomiar na pełnych danych (quickstart §4–§5): start ≤ 2 s, ~23 tys. produktów ≤ 5 min, lista i zapis formularza w trakcie ≤ 1 s; wynik do `docs/context/readme-notes.md`; przekroczenie → osobny `perf(bulk)`

**Commit**: `feat(bulk): recent operations on the list` + `docs(bulk): bulk update timing on full data`

---

## Phase 7: Polish

- [ ] T021 [P] `docs/context/readme-notes.md`: uproszczenia 004 — jeden worker / wiele instancji (SKIP LOCKED gotowe), brak wznawiania przerwanych i cofania, brak „dodaj do istniejących”, brak sprzątania starych jobów, brak autora operacji; kiedy kolejka (Kafka) zamiast tabeli
- [ ] T022 Walidacja quickstart.md §1–§7 (w tym restart backendu w trakcie → „przerwana”)

**Commit**: `docs: readme notes after 004`

---

## Dependencies & Execution Order

- Setup → Foundational (T003–T005 równolegle, potem T006 → T007 → T008 → T009) → US1 → US2 → US3 → US4 → Polish.
- US2 to testy i ewentualne poprawki ścieżki z fazy 2 — niezależne od frontu US1; można zrobić przed T011–T014.
- US1, US3 i US4 rozbudowują `ProductListPage.tsx` → sekwencyjnie; `BulkJobIT.java` rośnie w T010, T015, T018.

## Parallel Opportunities

- T001 i T002; T003, T004 i T005 (różne pliki).
- T011 (typy frontu) równolegle z backendem fazy 2.
- T015 (backend US2) równolegle z T012–T014 (front US1).
- T021 w dowolnym momencie po fazie 2.

## Implementation Strategy

1. Setup + Foundational → operacja przez API od startu do raportu.
2. US1 (MVP) → test `BulkJobIT`, okno operacji i strona statusu dla „wszystkich z filtra”.
3. US2 → reguły na mieszanym zbiorze (najważniejszy test 004).
4. US3, US4 → ręczne zaznaczenie, ostatnie operacje, pomiar na pełnych danych.
5. Polish → README, walidacja quickstart.
