# Sposób pracy

Materiał roboczy: plan pracy ustalony na początku i stan jego realizacji.

## Plan dnia (timeboxy)
| Etap | Czas | Wynik |
| --- | --- | --- |
| Zrozumienie i decyzje | 45 min | checklista wymagań, decyzje w [`decisions.md`](decisions.md), lista uproszczeń |
| Szkielet | 30 min | monorepo `backend/` + `frontend/` + `docker-compose.yml`, działa `docker compose up` |
| Plaster 1: dane i generator | 1,5 h | schemat, Flyway, generator, `EXPLAIN` zapytań listy |
| Plaster 2: lista | 2 h | API z filtrami, tabela, filtry w URL |
| Plaster 3: formularz | 2 h | dynamiczny formularz, walidacja, `@Version`, dodawanie do słownika |
| Plaster 4: zmiana masowa | 1,5 h | zadanie w tabeli, partie, raport, odpytywanie statusu |
| Domknięcie | 1 h | uruchomienie od zera, README i dokumentacja, przejście rozwiązania na głos |

Plaster przekracza czas → dociągnij do działania, zapisz uproszczenie, idź dalej.
Tnij wygląd UI i funkcje poboczne, nigdy regułę ACTIVE, wydajność na pełnych danych ani dokumentację.

Pierwotny plan zakładał osobne pliki ADR w `docs/adr/`. Zrezygnowałem z nich 30.11: decyzje z alternatywami
są w [`docs/architektura.md`](../architektura.md).

## Spec Kit (odchudzony)
Instalacja:
```bash
uv tool install specify-cli --from git+https://github.com/github/spec-kit.git
specify init . --ai claude
```
Spec Kit 1.4.6 (integracja Claude, skrypty PowerShell): komendy z myślnikiem, np. `/speckit-specify`.
`.specify/` i `specs/` zostają w repo; repo startuje bez Spec Kit.

Przy jednym dniu:
1. `/speckit-constitution`: raz.
2. `/speckit-specify`: CO i DLACZEGO (fragment `task-spec.md`, bez stacku).
3. `/speckit-clarify`: odpowiedzi daje Paweł.
4. `/speckit-plan`: kluczowe decyzje z `decisions.md` podaje Paweł, nie agent.
5. `/speckit-tasks` → `/speckit-implement` porcjami; po każdym zadaniu review, test, commit.
Pominięte: `checklist`, `analyze`, `converge`.

Specyfikacje (wszystkie zrealizowane, w `tasks.md` nie ma otwartych zadań):
`001-data-model-and-generator` → `002-product-list` → `003-product-form` → `004-bulk-update`.

Konstytucja: `.specify/memory/constitution.md`.

## Commity
- Małe, opisowe, bez squasha, w konwencji `feat(scope)`, `fix(scope)`, `perf(scope)`, `docs`, `refactor`.
- Historia pokazuje tok myślenia, łącznie z poprawkami po review (`fix(...)`).
- Commity bez dopisków `Co-Authored-By`.

## Praca z AI: notatki na bieżąco
Notatki z sesji: [`ai-notes.md`](ai-notes.md). Na ich podstawie powstał [`docs/praca-z-ai.md`](../praca-z-ai.md).
Każdy wygenerowany fragment przeczytany i zrozumiany przed commitem.

## Dokumentacja: struktura
- [`README.md`](../../README.md): opis projektu, spis dokumentów, najważniejsze decyzje w skrócie, uruchomienie.
- [`docs/architektura.md`](../architektura.md): model danych i decyzje z odrzuconymi wariantami.
- [`docs/mapa-kodu.md`](../mapa-kodu.md): który plik za co odpowiada, API, migracje, konfiguracja.
- [`docs/wydajnosc.md`](../wydajnosc.md): `EXPLAIN ANALYZE`, indeksy, czasy.
- [`docs/uproszczenia.md`](../uproszczenia.md): uproszczenia i co dalej (z sekcji C [`pitfalls.md`](pitfalls.md)).
- [`docs/praca-z-ai.md`](../praca-z-ai.md): praca z AI.

## Checklista przed oddaniem
- [x] `docker compose down -v && docker compose up` działa od zera (ostatnio 30.11 23:02: gotowe po 74 s)
- [x] Generator ładuje pełny wolumen w rozsądnym czasie (54–58 s) i kończy się `ANALYZE`
- [x] Test reguły ACTIVE: żaden aktywny produkt nie ma brakujących wymaganych atrybutów (`GeneratedDataInvariantsIT`)
- [x] Test konfliktu wersji (409), także dwa zapisy w tej samej chwili (`ProductApiIT`)
- [x] Test zmiany masowej z mieszanymi kategoriami i aktywnymi produktami (`BulkJobIT`)
- [x] Test duplikatu w słowniku: wielkość liter, spacje, równoczesne dodanie (`DictionaryNormalizerTest`, `DictionaryServiceIT`)
- [x] `EXPLAIN ANALYZE` najgorszych zapytań w dokumentacji ([`docs/wydajnosc.md`](../wydajnosc.md))
- [x] Odświeżenie i wysłany link odtwarzają filtry, sortowanie i stronę (sprawdzone w przeglądarce, 002)
- [x] Dokumentacja kompletna; historia commitów niespłaszczona
- [ ] Każda linijka zrozumiana (do potwierdzenia przez Pawła)
- [x] Pełne sprawdzenie od zera po zmianach z 30.11: `down -v`, `up --build`, 95 testów backendu bez błędów, lista, formularz i adres w przeglądarce (30.11 23:02–23:10)
- [x] Podział backendu na warstwy sprawdzony: 95 testów, `up --build`, API i przeglądarka (01.12 00:15, `readme-notes.md`)
- [ ] Pomiary w `docs/wydajnosc.md` powtórzone na danych z generatora po zmianach z 30.11 22:07–22:32 (patrz `readme-notes.md`)
