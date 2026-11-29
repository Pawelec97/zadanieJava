# Implementation Plan: Formularz produktu

**Branch**: brak — `main` | **Date**: 2026-11-29 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/003-product-form/spec.md`

## Summary

REST nad istniejącą ścieżką zapisu z 001: odczyt produktu z wartościami i etykietami słownika, definicje pól
(efektywne atrybuty kategorii), `POST`/`PUT` przez `ProductService.save` (jedna walidacja, wersja, kompletność),
`409` przy nieaktualnej wersji, dodawanie wartości słownika przez `DictionaryService.addValue`. Front: React
Hook Form + zod z dynamicznym schematem, kompletność na żywo, podgląd usuwanych wartości przy zmianie
kategorii (wysyłane tylko atrybuty bieżącej kategorii), obsługa konfliktu bez utraty danych, ostrzeżenie
o niezapisanych zmianach. Bez zmian schematu bazy.
Szczegóły: [research.md](research.md), [data-model.md](data-model.md), [contracts/api.md](contracts/api.md).

## Decyzje Pawła spoza decisions.md

| # | Kwestia | Wybór | Gdzie |
|---|---|---|---|
| D1 | Wersja w żądaniu zapisu | **✅ pole `version` w treści `PUT`** (nie `ETag`/`If-Match`) | research R2 |

Przyjęte 2026-11-29 (wpisane też do `docs/context/decisions.md`).

## Technical Context

**Language/Version**: Java 21, TypeScript

**Primary Dependencies**: Spring Boot 3.5.16 (Web, Data JPA, JDBC); front: React 19, Mantine 9, TanStack Query,
react-router 8 (przejście na `createBrowserRouter` dla `useBlocker`), **React Hook Form + zod** (nowe, ze stacku
w CLAUDE.md)

**Storage**: PostgreSQL 16 — bez zmian schematu

**Testing**: JUnit 5 + Testcontainers + MockMvc (`ProductApiIT`), Vitest

**Target Platform**: `docker compose up`, przeglądarka desktop

**Project Type**: aplikacja webowa

**Performance Goals**: otwarcie formularza, zapis, zmiana kategorii ≤ 1 s; podpowiedzi ≤ 300 ms (SC-001–004)

**Constraints**: jedna ścieżka zapisu (konstytucja I); stała liczba zapytań na odczyt/zapis niezależnie od
liczby atrybutów (bez N+1); liczby bez utraty precyzji (tekst dziesiętny w JSON)

**Scale/Scope**: ~15–30 atrybutów na kategorię, słowniki do 25 000 wartości

## Constitution Check

| Zasada | Status | Jak spełniona |
|---|---|---|
| I. Niezmiennik ACTIVE w domenie | ✅ | `POST`/`PUT` → `ProductService.save` (001) — ta sama walidacja i transakcja co bulk w 004; front nie ma własnej ścieżki zapisu |
| II. Backend źródłem prawdy | ✅ | front dubluje tylko format i wymagane (Clarifications Q3); błędy backendu per pole przez ProblemDetail → `setError`; `409` dla konfliktu |
| III. Wydajność | ✅ | odczyt produktu 2 zapytania, definicje 1 zapytanie, zapis — stała liczba zapytań (batch wstawień, 001) |
| IV. Testy tam, gdzie ryzyko | ✅ | `ProductApiIT`: konflikt wersji (409), ACTIVE/zmiana kategorii, słownik; Vitest: kompletność i payload |
| V. Prostota | ✅ | bez nowych tabel i warstw; podgląd zmiany kategorii liczony na froncie z już pobieranych definicji |
| Ograniczenia technologiczne | ✅ | RHF + zod zgodnie z CLAUDE.md |

Re-check po Phase 1: bez zmian.

## Project Structure

### Documentation (this feature)

```text
specs/003-product-form/
├── spec.md, plan.md, research.md, data-model.md, quickstart.md
├── contracts/api.md
├── checklists/requirements.md
└── tasks.md            # /speckit-tasks
```

### Source Code

```text
backend/src/main/java/com/pawelec97/catalog/
├── product/ProductController.java          # GET/POST/PUT /api/products[/{id}]
├── product/ProductDetailsQuery.java        # odczyt produktu + wartości z etykietami (2 zapytania)
├── category/CategoryController.java        # + GET /api/categories/{id}/attributes
├── category/EffectiveAttributesQuery.java  # + nazwa atrybutu, kolejność pól
├── attribute/AttributeController.java      # + POST /api/attributes/{id}/values
└── ApiExceptionHandler.java                # + 409 (optimistic lock), 404
backend/src/test/java/com/pawelec97/catalog/product/ProductApiIT.java

frontend/src/
├── main.tsx                     # createBrowserRouter: /, /products/new, /products/:id
├── productForm.ts               # isFilled, kompletność, liczby, payload, podgląd usuwanych wartości
├── productForm.test.ts          # Vitest
├── ProductFormPage.tsx          # RHF + zod, pola stałe, konflikt, niezapisane zmiany
├── AttributeField.tsx           # pole wg typu (tekst/liczba/tak-nie/słownik, wielowartościowe)
└── ProductListPage.tsx          # klik w wiersz, „Nowy produkt”
```

**Structure Decision**: istniejące pakiety obszarów; front — jedna strona formularza, komponent pola atrybutu
i czysty moduł reguł formularza (testowalny w Vitest).

## Complexity Tracking

Brak naruszeń konstytucji.
