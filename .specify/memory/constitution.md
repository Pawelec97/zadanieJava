# Katalog produktów — Konstytucja

## Core Principles

### I. Niezmiennik ACTIVE w domenie (NIENEGOCJOWALNE)

- Produkt `ACTIVE` MUSI mieć zawsze wszystkie wymagane atrybuty swojej kategorii, łącznie
  z odziedziczonymi po kategoriach nadrzędnych.
- Reguła jest sprawdzana wyłącznie w warstwie domeny, w jednym miejscu, w tej samej transakcji
  co zapis. Formularz, zmiana kategorii i zmiana masowa MUSZĄ przechodzić przez tę samą walidację.
- Każdy zapis wartości atrybutów MUSI aktualizować wiersz `product` (`version`, `modified_at`,
  `required_filled`, `required_total`).
- `isFilled`: `false` i `0` są uzupełnione; `""`, same białe znaki, `null` i pusta lista — nie.

Uzasadnienie: niezmiennik obowiązuje cały czas, niezależnie od ścieżki zmiany. Jedno miejsce
reguły wyklucza rozjazd ścieżek, a aktualizacja wiersza `product` sprawia, że `@Version` chroni
również przed konfliktami na samych wartościach atrybutów.

### II. Backend jako źródło prawdy walidacji

- Backend MUSI walidować każde wejście i zwracać błędy per pole w formacie `ProblemDetail`.
- Frontend MOŻE dublować walidację dla wygody użytkownika, ale nigdy jej nie zastępuje.
- Konflikt równoczesnej edycji MUSI kończyć się odpowiedzią `409` (optymistyczne blokowanie).
- EAN przechowywany jako `varchar` i walidowany z cyfrą kontrolną.

Uzasadnienie: zmiana masowa i inne ścieżki omijają formularz — tylko backend widzi wszystkie.

### III. Wydajność na pełnym wolumenie

- Rozwiązanie MUSI działać sprawnie na 200 000 produktów, ~4 mln wartości atrybutów
  i słowniku z 50 000 pozycji.
- Zakaz `saveAll` przy dużych wolumenach i zakaz N+1.
- Zapytania listy MUSZĄ być sprawdzone `EXPLAIN ANALYZE` na pełnych danych; wyniki trafiają
  do README.
- Sortowanie ZAWSZE z `id` jako tiebreakerem.

Uzasadnienie: wydajność na pełnych danych jest jawnym wymaganiem zadania i nie podlega cięciu.

### IV. Testy tam, gdzie jest ryzyko

- Testy są OBOWIĄZKOWE dla: reguły ACTIVE, konfliktu wersji, zmiany masowej (mieszane
  kategorie, aktywne produkty) i duplikatów w słowniku (wielkość liter, spacje, równoczesne
  dodanie).
- Testy integracyjne działają na prawdziwym PostgreSQL przez Testcontainers — bez H2.
- Kod o niskim ryzyku (proste mapowania, widoki) nie wymaga testów.

Uzasadnienie: ograniczony czas idzie tam, gdzie błąd łamie niezmiennik albo dane.

### V. Prostota ponad abstrakcje

- Zakaz abstrakcji, modułów, warstw i infrastruktury „na przyszłość”.
- Przy wątpliwości wybieramy prostsze rozwiązanie, a uproszczenie dopisujemy do
  `docs/context/readme-notes.md` (trafia do README).
- Infrastruktura, której świadomie nie ma, jest opisana w README z warunkiem, kiedy byłaby
  potrzebna.

Uzasadnienie: rozwiązanie jest oceniane jako jeden dzień pracy, a autor tłumaczy każdą linijkę.

## Ograniczenia technologiczne

- Backend: Java 21, Spring Boot 3, PostgreSQL 16, Flyway; JPA do zapisów, jOOQ albo JdbcTemplate
  do dynamicznego zapytania listy.
- Frontend: React + TypeScript, Vite, TanStack Query, React Hook Form + zod, gotowa biblioteka
  komponentów (Mantine lub MUI).
- Testy: JUnit 5 + Testcontainers, Vitest.
- Uruchomienie: `docker compose up` (db + backend + frontend).
- Zakazane: Kafka, Redis, Elasticsearch — tylko opis w README.
- Zmiana stacku wymaga zgody autora.

## Sposób pracy

- Małe kroki; każdy kończy się działającą wersją, a `docker compose up` działa przez cały czas.
- Małe, opisowe commity bez squasha (`feat(scope): …`, `fix(scope): …`, `perf(scope): …`).
  Agent commituje po każdej porcji z zielonymi testami, bez dopisków w komunikacie; autor robi
  review na historii, a uwagi trafiają jako kolejne commity. Bez push i przepisywania historii.
- Kluczowe decyzje architektoniczne podejmuje autor; nieustalone kwestie są pytaniami, nie
  założeniami agenta.
- Każdy fragment wygenerowany przez AI jest przeczytany i zrozumiany przed commitem; praca z AI
  jest notowana w `notes/ai.md`.

## Governance

- Konstytucja ma pierwszeństwo przed innymi praktykami w projekcie; `CLAUDE.md` i
  `docs/context/` ją uzupełniają.
- Zmiany konstytucji wyłącznie za zgodą autora (Paweł), z podbiciem wersji: MAJOR — usunięcie
  lub redefinicja zasady, MINOR — nowa zasada lub sekcja, PATCH — doprecyzowanie.
- Każdy plan (`/speckit-plan`) i review zmiany sprawdza zgodność z zasadami I–V; odstępstwo
  wymaga uzasadnienia w planie.

**Version**: 1.1.0 | **Ratified**: 2026-11-29 | **Last Amended**: 2026-11-29
