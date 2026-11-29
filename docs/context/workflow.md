# Sposób pracy

## Plan dnia (timeboxy)
| Etap | Czas | Wynik |
| --- | --- | --- |
| Zrozumienie i decyzje | 45 min | checklista wymagań, ADR-y w `docs/adr/`, lista uproszczeń |
| Szkielet | 30 min | monorepo `backend/` + `frontend/` + `docker-compose.yml`, działa `docker compose up` |
| Plaster 1: dane i generator | 1,5 h | schemat, Flyway, generator, `EXPLAIN` zapytań listy |
| Plaster 2: lista | 2 h | API z filtrami, tabela, filtry w URL |
| Plaster 3: formularz | 2 h | dynamiczny formularz, walidacja, `@Version`, dodawanie do słownika |
| Plaster 4: zmiana masowa | 1,5 h | job, batche, raport, polling statusu |
| Domknięcie | 1 h | uruchomienie od zera, README, przejście rozwiązania na głos |

Plaster przekracza czas → dociągnij do działania, zapisz uproszczenie w README, idź dalej.
Tnij wygląd UI i funkcje poboczne, nigdy regułę ACTIVE, wydajność na pełnych danych ani README.

## Spec Kit (odchudzony)
Instalacja:
```bash
uv tool install specify-cli --from git+https://github.com/github/spec-kit.git
specify init . --ai claude
```
Spec Kit 1.4.6 (integracja Claude, skrypty PowerShell): komendy z myślnikiem, np. `/speckit-specify`.
`.specify/` i `specs/` zostają w repo; repo startuje bez Spec Kit.

Przy jednym dniu:
1. `/speckit-constitution` — raz (treść poniżej).
2. `/speckit-specify` — CO i DLACZEGO (fragment `task-spec.md`, bez stacku).
3. `/speckit-clarify` — odpowiedzi daje Paweł.
4. `/speckit-plan` — kluczowe decyzje z `decisions.md` podaje Paweł, nie agent.
5. `/speckit-tasks` → `/speckit-implement` porcjami; po każdym zadaniu review, test, commit.
Pominąć: `checklist`, `analyze`, `converge`.

Kolejność specyfikacji: `001-data-model-and-generator` → `002-product-list` → `003-product-form` → `004-bulk-update`.

### Szkic konstytucji
- Java 21, Spring Boot 3, PostgreSQL, Flyway; React + TypeScript, Vite.
- Reguła ACTIVE pilnowana wyłącznie w warstwie domeny, w jednym miejscu, w transakcji zapisu.
- Każda zmiana z testem tam, gdzie jest ryzyko; testy integracyjne na Testcontainers.
- Małe commity, start przez `docker compose up`.
- Zakaz `saveAll` przy dużych wolumenach i N+1; zapytania listy sprawdzane `EXPLAIN ANALYZE` na pełnych danych.
- Prostota ponad abstrakcje; brak infrastruktury poza Postgresem.

## Commity
- Małe, opisowe, bez squasha: `feat(list): category subtree filter via materialized path`.
- Historia pokazuje tok myślenia, łącznie z poprawkami (`perf(list): add trigram index after EXPLAIN`).

## Praca z AI — notatki na bieżąco
Prowadzić `notes/ai.md`: do czego AI było użyte, gdzie się sprawdziło, gdzie trzeba było poprawiać
(np. N+1, `saveAll`, brakujące indeksy, `!value` w walidacji). Na końcu z tego powstaje sekcja README.
Każdy wygenerowany fragment przeczytany i zrozumiany przed commitem.

## README — struktura
1. Uruchomienie (`docker compose up`, czas generowania danych, adresy)
2. Architektura i kluczowe decyzje + rozważane alternatywy (linki do `docs/adr/`)
3. Wydajność: zapytania listy, indeksy, wyniki `EXPLAIN ANALYZE`
4. Uproszczenia i co dalej (sekcja C z `pitfalls.md`, infrastruktura z `decisions.md`)
5. Praca z AI

## Checklista przed oddaniem
- [ ] `docker compose down -v && docker compose up` działa od zera
- [ ] Generator ładuje pełny wolumen w rozsądnym czasie i kończy się `ANALYZE`
- [ ] Test niezmiennika: żaden ACTIVE nie ma brakujących wymaganych atrybutów
- [ ] Test konfliktu wersji (409)
- [ ] Test bulka z mieszanymi kategoriami i aktywnymi produktami
- [ ] Test duplikatu w słowniku (wielkość liter, spacje, równoczesne dodanie)
- [ ] `EXPLAIN ANALYZE` najgorszych zapytań w README
- [ ] Odświeżenie i wysłany link odtwarzają filtry, sortowanie i stronę
- [ ] README kompletne; historia commitów niespłaszczona
- [ ] Każda linijka zrozumiana
