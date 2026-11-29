# Implementation Plan: Model danych katalogu i generator danych

**Branch**: brak — `main` | **Date**: 2026-11-29 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/001-data-model-and-generator/spec.md`

## Summary

Schemat katalogu (kategorie z materialized path, atrybuty, przypisania z zaostrzaniem wymagania,
współdzielone słowniki, produkty, EAV z typowanymi kolumnami) w migracjach Flyway; reguły domenowe
(`isFilled`, kompletność, niezmiennik ACTIVE, EAN-13, normalizacja słownika) w jednym miejscu;
generator ~200 tys. produktów / ~4 mln wartości ładowany `COPY` w migracji Java Flyway, z gotowością
systemu dopiero po załadowaniu. Szczegóły: [research.md](research.md), [data-model.md](data-model.md).

## Decyzje Pawła spoza decisions.md (D1–D5)

| # | Kwestia | Rekomendacja | Gdzie |
|---|---|---|---|
| D1 | Wariant ścieżki kategorii | **✅ tekst `'/1/5/23/'` + `LIKE`** (bez `ltree`) | research R2 |
| D2 | Mechanizm generatora | **✅ Java migration Flyway jako bean Springa** | research R3 |
| D3 | Technika ładowania | **✅ `COPY FROM STDIN` (CopyManager)** | research R4 |
| D4 | Stałe ziarno losowania | **✅ tak** — ziarno w konfiguracji, generator jednowątkowy | research R6 |
| D5 | Uruchamianie testów z Testcontainers | **✅ w WSL**: JDK 21 w WSL + Maven Wrapper w `backend/` | research R10 |

Wszystkie decyzje D1–D5 przyjęte 2026-11-29 (wpisane też do `docs/context/decisions.md`).

D2 przyjęte → w spec.md zaktualizowano założenie o przerwanym ładowaniu (rollback migracji →
automatyczne ponowienie przy następnym starcie).

## Technical Context

**Language/Version**: Java 21 (backend); TypeScript (frontend — tylko komunikat ładowania)

**Primary Dependencies**: Spring Boot 3.5.16 (Web, Data JPA, Validation, Actuator), Flyway,
sterownik PostgreSQL (`CopyManager`); bez nowych zależności

**Storage**: PostgreSQL 16

**Testing**: JUnit 5 + Testcontainers (PostgreSQL 16); Vitest — nie dotyczy tego specu

**Target Platform**: kontenery Linux (`docker compose up`)

**Project Type**: aplikacja webowa (backend + frontend), ten spec — głównie backend/baza

**Performance Goals**: pełne dane ≤ 5 min od startu (SC-001), oczekiwane 1–2 min

**Constraints**: zakaz `saveAll`/N+1 przy wolumenie (konstytucja III); generator strumieniowy,
pamięć niezależna od liczby wierszy; `ANALYZE` po imporcie

**Scale/Scope**: 200 000 produktów, ~500 kategorii (głębokość do 6), ~300 atrybutów,
~50 000 wartości słownika, ~4 mln wartości atrybutów

## Constitution Check

| Zasada | Status | Jak spełniona |
|---|---|---|
| I. Niezmiennik ACTIVE w domenie | ✅ (z uzasadnieniem) | jedna klasa reguł; zapis i generator wołają tę samą; CHECK w bazie jako druga linia; kompletność i wersja w wierszu `product` — zob. Complexity Tracking |
| II. Backend źródłem prawdy | ✅ | walidacja w domenie, błędy z listą brakujących atrybutów; EAN-13 z cyfrą kontrolną, `varchar` |
| III. Wydajność na pełnym wolumenie | ✅ | `COPY` strumieniowo, indeksy po danych, `ANALYZE`; brak `saveAll`; efektywne atrybuty jednym zapytaniem |
| IV. Testy tam, gdzie ryzyko | ✅ | reguła ACTIVE, duplikaty słownika (w tym równoczesne), niezmienniki po generatorze — Testcontainers, bez H2 |
| V. Prostota | ✅ | pakiety per obszar, bez warstw; bez nowych zależności; edycja definicji poza zakresem |
| Ograniczenia technologiczne | ✅ | tylko ustalony stack |

Re-check po Phase 1: bez zmian — projekt w data-model.md nie wprowadza nowych naruszeń.

## Project Structure

### Documentation (this feature)

```text
specs/001-data-model-and-generator/
├── spec.md
├── plan.md              # ten plik
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── readiness.md
├── checklists/
│   └── requirements.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
backend/src/main/java/com/pawelec97/catalog/
├── category/            # Category (encja), zapytanie o efektywne atrybuty
├── attribute/           # Attribute, CategoryAttribute, AttributeType
├── dictionary/          # Dictionary, DictionaryValue, normalizacja, dodawanie ON CONFLICT
├── product/             # Product, ProductAttributeValue, reguły (isFilled, kompletność,
│                        #   niezmiennik, EAN), serwis zapisu w jednej transakcji
└── generator/           # V2__GenerateData (Java migration), rozkłady, zapis COPY
backend/src/main/resources/db/migration/
├── V1__schema.sql
└── V3__indexes.sql
backend/src/test/java/com/pawelec97/catalog/
├── product/             # testy jednostkowe reguł + integracyjne zapisu
├── dictionary/          # duplikaty, równoczesne dodanie
└── generator/           # niezmienniki na wygenerowanym (małym) zbiorze
frontend/src/App.tsx     # komunikat „Trwa ładowanie danych…” (contracts/readiness.md)
```

**Structure Decision**: istniejące `backend/` i `frontend/` ze szkieletu; pakiety per obszar
domeny zamiast warstw (research R11).

## Complexity Tracking

| Odstępstwo | Dlaczego potrzebne | Prostsza alternatywa odrzucona, bo |
|---|---|---|
| Generator zapisuje z pominięciem serwisu zapisu/JPA | 200 tys. produktów i 4 mln wartości w ≤ 5 min | zapis przez JPA/serwis to setki tysięcy transakcji i encji — łamie zasadę III; reguła pozostaje jedna (ta sama klasa), a niezmiennik weryfikuje test na całej bazie |
