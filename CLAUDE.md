# CLAUDE.md — Katalog produktów (zadanie rekrutacyjne, Senior Fullstack)

## Kontekst
Zadanie domowe na rozmowę rekrutacyjną: prosty katalog produktów dla sklepu internetowego.
Firma ocenia rozwiązanie jako **wynik jednego dnia pracy (4–6 h)**. Na rozmowie autor
(Paweł) przechodzi przez kod i tłumaczy każdą decyzję — **każda linijka jest traktowana jako jego**.

Szczegóły:
- `docs/context/task-spec.md` — wymagania z treści zadania
- `docs/context/decisions.md` — stack, model danych, decyzje do ADR
- `docs/context/pitfalls.md` — pułapki: co budować, co tylko opisać w README
- `docs/context/workflow.md` — sposób pracy, Spec Kit, timeboxy, commity

## Stack (ustalony — nie zmieniaj bez pytania)
- Backend: Java 21, Spring Boot 3, PostgreSQL 16, Flyway, JPA (zapisy) + jOOQ/JdbcTemplate (zapytanie listy)
- Frontend: React + TypeScript, Vite, TanStack Query, React Hook Form + zod, gotowa biblioteka komponentów (Mantine lub MUI)
- Testy: JUnit 5 + Testcontainers (Postgres), Vitest
- Uruchomienie: `docker compose up` (db + backend + frontend)
- **Bez** Kafki, Redisa, Elasticsearcha — tylko opis w README, kiedy byłyby potrzebne

## Zasady twarde
1. **Reguła ACTIVE w jednym miejscu w domenie.** Produkt ACTIVE zawsze ma wszystkie wymagane
   atrybuty kategorii (z dziedziczonymi). Formularz, zmiana kategorii i zmiana masowa przechodzą
   przez tę samą walidację, w tej samej transakcji co zapis.
2. **Każdy zapis wartości atrybutów aktualizuje wiersz `product`** (version, modified_at,
   required_filled, required_total). Inaczej `@Version` nie chroni przed konfliktami.
3. **`isFilled`**: `false` i `0` są uzupełnione; `""`, same białe znaki, `null` i pusta lista — nie.
4. Backend jest źródłem prawdy walidacji; błędy per pole (ProblemDetail). Front tylko dubluje.
5. Brak `saveAll` przy dużych wolumenach, brak N+1. Zapytania listy sprawdzane `EXPLAIN ANALYZE` na pełnych danych.
6. EAN jako `varchar`, walidacja cyfry kontrolnej.
7. Sortowanie zawsze z `id` jako tiebreakerem.

## Zasady pracy
- Małe kroki, każdy kończy się działającą wersją. **Commituj sam po każdej porcji, gdy testy
  przechodzą** — Paweł robi review na historii; uwagi naprawiamy kolejnym commitem `fix(...)`.
- Komunikaty w konwencji `feat(scope): …`, `fix(scope): …`, `perf(scope): …`, **bez dopisków**
  (żadnego `Co-Authored-By` ani stopek).
- Nigdy: `push`, `--amend`, rebase, przepisywanie historii, `--no-verify`.
- **Czytelność kodu dla człowieka jest priorytetem.** Backend: pakiety według funkcji, w każdym warstwy
  `web` (kontrolery, `dto`, `mapper` MapStruct) / `service` (interfejs + `Impl`) / `repository` (interfejs +
  implementacja) / `domain`; wspólne rzeczy w `common`. Helpery w osobnych klasach.
- Nie dodawaj infrastruktury ponad potrzeby zadania (Kafka, Redis, moduły Maven itp.).
  W razie wątpliwości: zrób prościej i dopisz uproszczenie do `docs/context/readme-notes.md`.
- Kluczowe decyzje architektoniczne podejmuje Paweł. Jeśli coś nie jest ustalone w `decisions.md`, zapytaj.
- Testy tam, gdzie jest ryzyko: reguła ACTIVE, konflikt wersji, zmiana masowa, duplikaty w słowniku.
