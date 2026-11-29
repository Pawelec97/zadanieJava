# Implementation Plan: Zmiana masowa

**Branch**: brak — `main` | **Date**: 2026-11-29 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/004-bulk-update/spec.md`

## Summary

Job w tabeli (`bulk_job` + `bulk_job_item` ze snapshotem id produktów), podejmowany przez poller `@Scheduled`
(`FOR UPDATE SKIP LOCKED`, jeden naraz). Każdy produkt zapisywany przez **`ProductService.save` we własnej transakcji**
(ta sama walidacja co formularz; częściowy sukces; konflikt → jedno ponowienie), wyniki i liczniki partiami po 500.
Raport z licznikami per powód i przykładami. Front: checkboxy na liście, „wszystkie spełniające filtry”, okno operacji,
strona statusu z odpytywaniem. Szczegóły: [research.md](research.md), [data-model.md](data-model.md),
[contracts/api.md](contracts/api.md).

## Decyzje

Wszystkie z `docs/context/decisions.md` (✅): 8, 8b, 9, 10, 11 oraz „Zapis w jobie bulk” (2026-11-29) — brak otwartych.

## Technical Context

**Language/Version**: Java 21, TypeScript

**Primary Dependencies**: Spring Boot 3.5.16 (Web, JDBC, Data JPA, scheduling); front: Mantine, TanStack Query, react-router

**Storage**: PostgreSQL 16 — migracja `V5__bulk_jobs.sql`

**Testing**: JUnit 5 + Testcontainers (`BulkJobIT`), Vitest (bez nowej logiki do testu jednostkowego — UI)

**Target Platform**: `docker compose up`

**Project Type**: aplikacja webowa

**Performance Goals**: start ≤ 2 s; ~25 tys. produktów ≤ 5 min; lista/formularz w trakcie ≤ 1 s (SC-001–003)

**Constraints**: jedna ścieżka zapisu (konstytucja I); krótkie transakcje (bez blokowania innych); snapshot jednym
`INSERT … SELECT` (bez przesyłania id przez sieć); raport bez listy wszystkich pozycji

**Scale/Scope**: do 200 000 produktów w operacji; typowo 1–25 tys.

## Constitution Check

| Zasada | Status | Jak spełniona |
|---|---|---|
| I. Niezmiennik ACTIVE w domenie | ✅ | każdy produkt przez `ProductService.save` — ta sama walidacja i transakcja co formularz |
| II. Backend źródłem prawdy | ✅ | definicja operacji walidowana na backendzie (`400` per pole), powody pominięć z kodów `ProductValidator` |
| III. Wydajność | ✅ | snapshot `INSERT … SELECT`, partie 500, krótkie transakcje, raport `GROUP BY`; pomiar na ~23 tys. |
| IV. Testy tam, gdzie ryzyko | ✅ | `BulkJobIT`: mieszane kategorie, ACTIVE/DRAFT, wyczyszczenie, zastąpienie, snapshot, restart |
| V. Prostota | ✅ | tabela zamiast kolejki; jeden worker; wersja partiowa tylko po pomiarze |

## Project Structure

```text
backend/src/main/java/com/pawelec97/catalog/
├── bulk/BulkJobController.java      # POST/GET /api/bulk-jobs
├── bulk/BulkJobService.java         # walidacja definicji, snapshot, odczyt raportu
├── bulk/BulkJobWorker.java          # poller @Scheduled, partie, wynik per produkt, INTERRUPTED po starcie
├── bulk/BulkProductUpdater.java     # jeden produkt: odczyt → command → ProductService.save (REQUIRES_NEW)
├── product/ProductListQuery.java    # + publiczny builder WHERE (snapshot „wszystkie spełniające filtry”)
├── product/ProductValidator.java    # + publiczne checkValue (walidacja wartości przed startem)
└── attribute/AttributeController.java # GET /api/attributes bez type → wszystkie
backend/src/main/resources/db/migration/V5__bulk_jobs.sql
backend/src/test/java/com/pawelec97/catalog/bulk/BulkJobIT.java

frontend/src/
├── ProductListPage.tsx      # checkboxy, „zaznacz wszystkie spełniające filtry”, link do ostatniej operacji
├── BulkUpdateModal.tsx      # atrybut, wartość wg typu / wyczyść, podsumowanie, start
└── BulkJobPage.tsx          # /bulk-jobs/:id — postęp, raport
```

## Complexity Tracking

Brak naruszeń konstytucji.
