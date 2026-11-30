# Katalog produktów

Panel katalogu produktów sklepu internetowego: drzewo kategorii z dziedziczonymi atrybutami, lista z filtrami
na 200 000 produktów, dynamiczny formularz z równoczesną edycją i zmiana masowa w tle.

Najważniejsza reguła zadania brzmi: **produkt aktywny zawsze ma wypełnione wszystkie wymagane atrybuty swojej
kategorii, łącznie z odziedziczonymi.** Pilnuje jej jedno miejsce w kodzie, niezależnie od tego, jak produkt
jest zmieniany.

**Stack:** Java 21, Spring Boot 3, PostgreSQL 16, Flyway · React + TypeScript, Vite, Mantine, TanStack Query,
React Hook Form + zod · JUnit 5 + Testcontainers, Vitest.

---

## Dokumentacja

| Dokument | Co w nim jest |
|---|---|
| [Architektura i decyzje](docs/architektura.md) | model danych, reguła produktu aktywnego, lista, formularz, zmiana masowa, generator, testy — każda decyzja z odrzuconymi alternatywami |
| [Wydajność](docs/wydajnosc.md) | `EXPLAIN ANALYZE` zapytań listy na pełnych danych, indeksy, czasy formularza i zmiany masowej |
| [Uproszczenia i co dalej](docs/uproszczenia.md) | czego świadomie nie zrobiłem (Kafka, Redis, Elasticsearch, edycja drzewa…) i jak bym to rozwinął |
| [Praca z AI](docs/praca-z-ai.md) | proces Spec Kit + Claude Code, gdzie korygowałem agenta, jakie błędy złapały testy i ręczna weryfikacja |

Materiały robocze: [`docs/context/`](docs/context) (treść zadania, decyzje, notatki z pomiarów),
[`specs/`](specs) (specyfikacje, plany i zadania części 001–004).

## W skrócie

- **Jedna ścieżka zapisu.** Formularz, zmiana kategorii i zmiana masowa przechodzą przez `ProductService.save` —
  walidacja i zapis w jednej transakcji, do tego `CHECK` w bazie. → [szczegóły](docs/architektura.md#3-najważniejsza-reguła-produkt-aktywny)
- **Model:** EAV z typowanymi kolumnami, drzewo jako materialized path, kompletność liczona przy zapisie.
  → [model danych](docs/architektura.md#2-model-danych)
- **Lista:** ręcznie składany SQL, stan w adresie URL; najgorszy zmierzony przypadek 64 ms.
  → [wydajność](docs/wydajnosc.md)
- **Równoczesna edycja:** optymistyczne blokowanie, `409` bez utraty wpisanych danych.
  → [formularz](docs/architektura.md#5-formularz-produktu)
- **Zmiana masowa:** job w tabeli, snapshot produktów, częściowy sukces z raportem; 23 068 produktów w 103 s.
  → [zmiana masowa](docs/architektura.md#6-zmiana-masowa)

---

## Uruchomienie

```bash
docker compose up --build
```

| Adres | Co |
|---|---|
| http://localhost:3000 | aplikacja (nginx: front + proxy `/api` do backendu — bez CORS) |
| http://localhost:3000/api/swagger-ui.html | Swagger UI (specyfikacja: `/api/v3/api-docs`) |
| http://localhost:8080/api/... | API backendu bezpośrednio |
| localhost:15432 | PostgreSQL (`catalog` / `catalog`; 15432, żeby nie kolidować z lokalnym PostgreSQL) |

- **Pierwszy start generuje pełny wolumen danych** (~1 min). W tym czasie front pokazuje „Trwa ładowanie danych…”
  i sam ponawia zapytania. Kolejne starty — ok. 5 s.
- Generator ma stałe ziarno — każdy czysty start daje identyczny zbiór (powtarzalne wyniki `EXPLAIN`).
- Ponowne wygenerowanie danych: `docker compose down -v && docker compose up --build`.

### Lokalnie w IntelliJ

Konfiguracje w `.run/` (działają też w Community Edition): najpierw `db` (`docker compose up db` przez WSL),
potem `backend + frontend`. Front na http://localhost:5173 z proxy `/api` do backendu, Swagger UI na
http://localhost:8080/api/swagger-ui.html.

### Testy

Testcontainers wymaga Dockera; na Windows uruchamiane w WSL.

```bash
cd backend && ./mvnw test      # 94 testy, w tym integracyjne na prawdziwym PostgreSQL 16
cd frontend && npm test        # Vitest: reguły formularza i parametry listy
```

Co jest testowane i gdzie: [architektura → testy](docs/architektura.md#8-testy).

## Struktura repozytorium

| Katalog | Zawartość |
|---|---|
| [`backend/`](backend) | Spring Boot — pakiety `category`, `attribute`, `dictionary`, `product`, `bulk`, `generator` |
| [`frontend/`](frontend) | React — lista (`ProductListPage`), formularz (`ProductFormPage`), zmiana masowa (`BulkUpdateModal`, `BulkJobPage`) |
| [`docs/`](docs) | dokumentacja (linki wyżej) i materiały robocze w `docs/context/` |
| [`specs/`](specs) | specyfikacje, plany i listy zadań 001–004 (Spec Kit) — źródło decyzji szczegółowych |

`.specify/` i `.claude/skills/` wygenerował `specify init` — to narzędzie, nie kod rozwiązania
(więcej w [Praca z AI](docs/praca-z-ai.md)).
