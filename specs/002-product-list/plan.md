# Implementation Plan: Lista produktów

**Branch**: brak — `main` | **Date**: 2026-11-29 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/002-product-list/spec.md`

## Summary

Lista produktów nad modelem z 001: jedno dynamiczne zapytanie SQL (strona + osobny dokładny licznik)
z filtrami fraza/EAN/prefiks EAN, poddrzewo kategorii (materialized path), status, para (atrybut,
wartość słownika) przez `EXISTS`, sortowanie po nazwie/dacie z `id` jako tiebreakerem i OFFSET;
indeksy `pg_trgm`, `(name, id)`, `(modified_at, id)` w `V4`; pomiar `EXPLAIN ANALYZE` na pełnych
danych. Front: Mantine + TanStack Query, cały stan w URL z łagodnym fallbackiem.
Szczegóły: [research.md](research.md), [data-model.md](data-model.md), [contracts/api.md](contracts/api.md).

## Decyzje Pawła spoza decisions.md (D1–D2)

| # | Kwestia | Rekomendacja | Gdzie |
|---|---|---|---|
| D1 | Budowa zapytania listy | **✅ `NamedParameterJdbcTemplate` + ręczny SQL** (bez jOOQ) | research R1 |
| D2 | Routing frontu | **✅ `react-router`** (`useSearchParams`; trasy potrzebne w 003) | research R11 |

Obie decyzje przyjęte 2026-11-29 (wpisane też do `docs/context/decisions.md`).

## Technical Context

**Language/Version**: Java 21 (backend), TypeScript (frontend)

**Primary Dependencies**: Spring Boot 3.5.16 (Web, JDBC), PostgreSQL `pg_trgm`; front: React 19,
Vite, Mantine, TanStack Query, (D2) react-router; testy: Vitest

**Storage**: PostgreSQL 16 — model z 001 + indeksy `V4`

**Testing**: JUnit 5 + Testcontainers (`ProductListQueryIT`), Vitest (parametry URL)

**Target Platform**: `docker compose up` (nginx → backend), przeglądarka desktop

**Project Type**: aplikacja webowa (backend + frontend)

**Performance Goals**: strona 1 + licznik ≤ 1 s (SC-001), strona 100 ≤ 2 s (SC-003), podpowiedzi
≤ 300 ms (SC-002) — na 200 000 produktów / 3,9 mln wartości

**Constraints**: brak N+1 (ścieżka kategorii zdenormalizowana), sortowanie zawsze z `id`,
parametry bindowane, kolumny sortowania z białej listy, plany zapytań w README

**Scale/Scope**: największa kategoria główna 69 884 produkty, najpopularniejsza wartość 23 068,
67 107 par z 1 produktem, słownik do 25 000 wartości

## Constitution Check

| Zasada | Status | Jak spełniona |
|---|---|---|
| I. Niezmiennik ACTIVE w domenie | ✅ n/d | lista tylko czyta; kompletność z wiersza `product` (001) |
| II. Backend źródłem prawdy | ✅ | walidacja parametrów na backendzie, `400` ProblemDetail per parametr; front tylko czyści link |
| III. Wydajność na pełnym wolumenie | ✅ | indeksy pod realne zapytania, `id` tiebreaker, brak N+1, `EXPLAIN ANALYZE` 8 przypadków na pełnych danych → README |
| IV. Testy tam, gdzie ryzyko | ✅ | `ProductListQueryIT` (poprawność filtrów, stabilność stron, licznik) + Vitest URL |
| V. Prostota | ✅ | jedno zapytanie bez ORM-owego DSL (D1), filtr kategorii jako wyszukiwalna lista zamiast drzewa |
| Ograniczenia technologiczne | ✅ | tylko ustalony stack; `pg_trgm` to rozszerzenie PostgreSQL (decisions.md ✅) |

Re-check po Phase 1: bez zmian.

## Project Structure

### Documentation (this feature)

```text
specs/002-product-list/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/api.md
├── checklists/requirements.md
└── tasks.md            # /speckit-tasks
```

### Source Code

```text
backend/src/main/java/com/pawelec97/catalog/
├── product/
│   ├── ProductListCriteria.java     # kryteria + walidacja parametrów
│   ├── ProductListQuery.java        # SQL strony i licznika (NamedParameterJdbcTemplate)
│   └── ProductListController.java   # GET /api/products
├── category/CategoryController.java          # GET /api/categories
├── attribute/AttributeController.java        # GET /api/attributes, /{id}/values
└── ApiExceptionHandler.java                  # 400 ProblemDetail z mapą errors
backend/src/main/resources/db/migration/V4__list_indexes.sql
backend/src/test/java/com/pawelec97/catalog/product/ProductListQueryIT.java

frontend/src/
├── main.tsx                 # MantineProvider, QueryClientProvider, Router
├── api.ts                   # fetch + typy z contracts/api.md
├── listParams.ts            # parse/serialize URL ↔ kryteria (+ fallback)
├── listParams.test.ts       # Vitest
└── ProductListPage.tsx      # filtry, tabela, paginacja
```

**Structure Decision**: istniejące `backend/` i `frontend/`; nowe klasy w pakietach obszarów;
front bez dodatkowych warstw — jedna strona + moduł parametrów + klient API.

## Complexity Tracking

Brak naruszeń konstytucji.
