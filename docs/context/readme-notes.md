# Notatki do README

Uproszczenia i decyzje zapisywane na bieżąco w trakcie pracy.

## Generator danych (spec 001) — pomiar 2026-11-29, WSL2, docker compose, ziarno 42
- Czysty start (`docker compose down -v && up`): **72 s** od `up` do gotowości; sam generator
  (migracja `V2`, `COPY`) **58 s**; migracje V1–V3 łącznie 60 s. Cel SC-001: ≤ 5 min.
- Wolumen: 200 000 produktów, 500 kategorii, 300 atrybutów, 50 000 wartości słownika,
  **3 889 184** wartości atrybutów (śr. 19,4 / produkt); baza 519 MB.
- Rozkład: DRAFT 30,0% (z nich 80,0% niekompletnych); głębokość drzewa max 6, liście na 5 różnych
  poziomach; top 1% wartości słownika = 68,6% użyć; 25 236 EAN-ów z zerem wiodącym.
- Niezmienniki na pełnych danych: 0 ACTIVE bez kompletu, 0 produktów poza liściem,
  0 rozbieżności zapisanej i przeliczonej kompletności.
- Restart z danymi: Flyway „Schema is up to date”, start 5 s, liczności bez zmian.
- Drugi czysty start (walidacja quickstart, po US2–US5): 65 s do gotowości, generator 54 s —
  **identyczne** liczności i rozkład co w pierwszym pomiarze (stałe ziarno → powtarzalny zbiór).
- Przerwanie migracji = rollback (sprawdzone na błędzie generatora w trakcie pracy: „Changes
  successfully rolled back”), następny start ładuje od nowa.

## Uproszczenia i co dalej (spec 001)
- **Brak edycji drzewa kategorii i definicji atrybutów.** Dane definicji powstają tylko w generatorze,
  więc reguła „redefinicja tylko zaostrza” (FR-005a) jest pilnowana w generatorze i testem na całej
  bazie, nie w API. Przy edycji: blokada oznaczenia atrybutu jako wymaganego, dopóki istnieją ACTIVE
  bez wartości (najpierw opcjonalny → zmiana masowa → wymagany); przeniesienie poddrzewa wymagałoby
  przepisania `path` i przeliczenia kompletności produktów w poddrzewie.
- **Tylko EAN-13.** EAN-8/GTIN-14 to ten sam algorytm cyfry kontrolnej, inne długości — mała zmiana
  w `Ean13` i CHECK w schemacie.
- **Generator jako migracja Flyway** wykonuje się raz: po zmianie logiki generatora trzeba
  `docker compose down -v`. Wznawianie przerwanego ładowania od miejsca przerwania — poza zakresem
  (przerwanie = rollback i ładowanie od nowa).
- **Front nie odróżnia „ładowanie danych” od „backend nie działa”** — w obu przypadkach nginx zwraca
  502/504 i widać „Trwa ładowanie danych…”. Produkcyjnie: osobny endpoint statusu ładowania albo
  readiness probe.
- **Wyścig na EAN** (dwa zapisy naraz) rozstrzyga UNIQUE w bazie i jest zamieniany na błąd pola;
  ścieżka bez testu wielowątkowego (zwykły duplikat ma test).
- **Wartości słownika z `nextval`** (INSERT … ON CONFLICT) — poprawne, dopóki wartości słownika
  nie są zapisywane przez JPA (pula id Hibernate przy `INCREMENT BY 50`).
- **Puste teksty nie są zapisywane** przez serwis zapisu (nie są wartością); generator celowo
  zapisuje część wartości z samych spacji, żeby sprawdzić regułę `isFilled` na prawdziwych danych.

## Praca z AI
- Praca metodą SDD z GitHub Spec Kit 1.4.6. Katalogi `.specify/` (skrypty, szablony, konfiguracja)
  i `.claude/skills/` wygenerował `specify init`; nie są kodem autora i nie podlegają ocenie.
  Własne treści autora: `.specify/memory/constitution.md` i katalog `specs/`.
