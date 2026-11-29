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
- Przerwanie migracji = rollback (sprawdzone na błędzie generatora w trakcie pracy: „Changes
  successfully rolled back”), następny start ładuje od nowa.

## Praca z AI
- Praca metodą SDD z GitHub Spec Kit 1.4.6. Katalogi `.specify/` (skrypty, szablony, konfiguracja)
  i `.claude/skills/` wygenerował `specify init`; nie są kodem autora i nie podlegają ocenie.
  Własne treści autora: `.specify/memory/constitution.md` i katalog `specs/`.
