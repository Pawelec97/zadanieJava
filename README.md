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
| [Architektura i decyzje](docs/architektura.md) | model danych, reguła produktu aktywnego, lista, formularz, zmiana masowa, generator, testy; każda decyzja z odrzuconymi wariantami |
| [Mapa kodu](docs/mapa-kodu.md) | który plik za co odpowiada: pakiety backendu, migracje, konfiguracja, endpointy API, ekrany i pliki frontendu, testy |
| [Wydajność](docs/wydajnosc.md) | `EXPLAIN ANALYZE` zapytań listy na pełnych danych, indeksy, czasy formularza i zmiany masowej |
| [Uproszczenia i co dalej](docs/uproszczenia.md) | czego świadomie nie zrobiłem (Kafka, Redis, Elasticsearch, edycja drzewa…) i jak bym to rozwinął |
| [Praca z AI](docs/praca-z-ai.md) | proces Spec Kit + Claude Code, gdzie korygowałem agenta, jakie błędy złapały testy i ręczna weryfikacja |

Materiały robocze: [`docs/context/`](docs/context) (treść zadania, decyzje, notatki z pomiarów),
[`specs/`](specs) (specyfikacje, plany i zadania części 001–004).

## W skrócie

- **Jedno miejsce zapisu.** Formularz, zmiana kategorii i zmiana masowa zapisują produkt przez
  [`ProductService.save`](backend/src/main/java/com/pawelec97/catalog/product/ProductService.java): walidacja
  i zapis w jednej transakcji, a do tego ograniczenie `CHECK` w bazie.
  → [szczegóły](docs/architektura.md#3-najważniejsza-reguła-produkt-aktywny)
- **Model:** każda wartość atrybutu w osobnym wierszu z kolumną na typ, drzewo kategorii jako ścieżka w kolumnie
  tekstowej, kompletność liczona przy zapisie. → [model danych](docs/architektura.md#2-model-danych)
- **Lista:** zapytanie pisane ręcznie w SQL, filtry w adresie strony; najwolniejszy zmierzony przypadek to 64 ms.
  → [wydajność](docs/wydajnosc.md)
- **Równoczesna edycja:** numer wersji produktu; przy konflikcie `409`, a wpisane dane zostają w formularzu.
  → [formularz](docs/architektura.md#5-formularz-produktu)
- **Zmiana masowa:** zadanie zapisane w tabeli, lista produktów ustalona na starcie, częściowy sukces z raportem;
  23 068 produktów w 103 s. → [zmiana masowa](docs/architektura.md#6-zmiana-masowa)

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
| [`backend/`](backend) | Spring Boot, pakiety `product`, `category`, `attribute`, `dictionary`, `bulk`, `generator` |
| [`frontend/src/`](frontend/src) | React, katalogi według ekranów: `list/` (lista), `form/` (formularz), `bulk/` (zmiana masowa) |
| [`docs/`](docs) | dokumentacja (linki wyżej) i materiały robocze w `docs/context/` |
| [`specs/`](specs) | specyfikacje, plany i listy zadań 001–004 (Spec Kit), źródło decyzji szczegółowych |

Opis każdego pliku: [mapa kodu](docs/mapa-kodu.md). Katalogi `.specify/` i `.claude/skills/` wygenerował
`specify init`. To narzędzie, a nie kod rozwiązania (więcej w [Praca z AI](docs/praca-z-ai.md)).
