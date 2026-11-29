# Research: 004 — zmiana masowa

Źródła: `docs/context/decisions.md` (✅ decyzje 8, 8b, 9, 10, 11 i „Zapis w jobie bulk”), `pitfalls.md` (A.3, C),
konstytucja v1.1.0, `spec.md` (z Clarifications), kod 001–003 (`ProductService`, `ProductValidator`,
`ProductDetailsQuery`, `ProductListCriteria`/`ProductListQuery`). Wszystkie decyzje przyjęte — brak otwartych.

---

## R1. Job w tabeli (decyzje 8, 8b; pitfalls A.3)

- **Decision**: tabele `bulk_job` (definicja, status, liczniki) i `bulk_job_item` (produkt + wynik + powód).
  `POST /api/bulk-jobs` zapisuje job `PENDING` i **snapshot id produktów** w jednej transakcji → `202` z id.
- **Rationale**: tabela daje status, postęp i raport „za darmo”; snapshot = zbiór ustalony przy starcie (FR-006);
  bez Kafki/Spring Batch (decisions.md).

## R2. Snapshot zbioru

- „Wszystkie spełniające filtry”: `INSERT INTO bulk_job_item (job_id, product_id) SELECT :job, p.id FROM product p
  <WHERE z kryteriów listy>` — **ten sam** builder warunków co `ProductListQuery` (refaktor: wydzielenie `where`
  do metody publicznej). Jedno zapytanie, bez przesyłania 25 tys. id przez sieć.
- Ręczny wybór: lista id z frontu → `INSERT … SELECT unnest(:ids) … WHERE EXISTS product` (nieistniejące pominięte).
- Liczba produktów zapisana w `bulk_job.total`.

## R3. Uruchamianie (decyzja 8b) i restart (pitfalls C)

- `@Scheduled(fixedDelay = 1 s)` podejmuje najstarszy `PENDING`:
  `UPDATE bulk_job SET status='RUNNING' … WHERE id = (SELECT id … WHERE status='PENDING' ORDER BY id LIMIT 1
  FOR UPDATE SKIP LOCKED) RETURNING id` — kolejka po kolei (FR-017), gotowe na wiele instancji.
- Po starcie aplikacji: `RUNNING` → `INTERRUPTED` (FR-018); wznawianie — README.
- W testach poller wyłączony właściwością; test woła jeden przebieg bezpośrednio (deterministycznie).

## R4. Zapis produktu (decyzja „Zapis w jobie bulk”, Clarifications Q1)

- Dla każdego produktu, **we własnej transakcji** (`TransactionTemplate`, `REQUIRES_NEW`): odczyt aktualnego stanu
  (`ProductDetailsQuery`, 2 zapytania) → `ProductCommand` z bieżącą wersją i podmienionymi wartościami jednego
  atrybutu (zastąp — decyzja 11; „wyczyść” — pusta lista) → `ProductService.save` (ta sama walidacja co formularz).
- Wynik:
  - sukces → `CHANGED`;
  - `ProductValidationException` → `SKIPPED` z powodem z kodu błędu (`ATTRIBUTE_NOT_IN_CATEGORY`, `REQUIRED_FOR_ACTIVE`,
    inne → kod jak jest);
  - konflikt wersji → jedno ponowienie od odczytu; ponowny → `FAILED` `CONCURRENT_MODIFICATION`;
  - inny wyjątek → `FAILED` `UNEXPECTED` (log), operacja trwa dalej (FR-013).
- Atrybut spoza kategorii: `ProductValidator` odrzuca wartości atrybutu spoza kategorii (`ATTRIBUTE_NOT_IN_CATEGORY`)
  — dla „wyczyść” (brak wartości) walidator nic nie zgłosi, więc job sprawdza przynależność wprost przed zapisem
  (ten sam `EffectiveAttributesQuery`) i pomija z tym samym powodem.
- Partie po 500 produktów: wyniki partii (`batchUpdate` na `bulk_job_item`) i liczniki `bulk_job` w jednej krótkiej
  transakcji po partii → postęp widoczny co kilka sekund (SC-002).
- Szacunek: ~8–10 zapytań na produkt, 2–4 min / 25 tys.; pomiar w quickstart; > 5 min → `perf(bulk)` z metodą partiową.

## R5. Walidacja definicji przed startem (FR-004)

- Atrybut istnieje; wartość zgodna z typem i (słownikowa) należy do słownika atrybutu; zbiór niepusty → inaczej `400`
  z `errors`. Sprawdzenie wartości przez wydzielony z `ProductValidator` publiczny `checkValue` (jedna reguła typu).

## R6. Raport (FR-015, pitfalls A.3)

- `GET /api/bulk-jobs/{id}`: status, liczniki z `bulk_job`, powody: `SELECT result, reason, count(*) … GROUP BY`
  + do 5 przykładowych produktów na powód (nazwa, id) — bez listy 25 tys. wierszy.
- `GET /api/bulk-jobs?limit=5` — ostatnie operacje (FR-016).

## R7. Front

- Kolumna z checkboxami; zaznaczenie w stanie strony listy (zbiór id), czyszczone przy zmianie filtrów z informacją
  (FR-002, Clarifications Q3); „Zaznacz wszystkie spełniające filtry (N)” → tryb „filtr” (wysyła bieżące kryteria).
- Okno zmiany masowej: atrybut (wszystkie atrybuty, wyszukiwanie), wartość wg typu (tekst/liczba/tak-nie/słownik
  z podpowiedziami) albo „wyczyść”, podsumowanie „Ustawisz X = Y dla N produktów”, start → `/bulk-jobs/:id`.
- Strona statusu: odpytywanie co 2 s do zakończenia (TanStack Query `refetchInterval`), pasek postępu, raport
  z licznikami i przykładami (linki do formularza); link „Ostatnia operacja” na liście.

## R8. Testy (konstytucja IV — „zmiana masowa” wprost)

- `BulkJobIT` (Testcontainers, własne dane): mieszane kategorie + ACTIVE/DRAFT — ustawienie (pominięcia
  `ATTRIBUTE_NOT_IN_CATEGORY`), wyczyszczenie wymaganego (`REQUIRED_FOR_ACTIVE` dla ACTIVE, DRAFT wyczyszczone),
  zastąpienie wielowartościowego, suma liczników = total, 0 ACTIVE bez kompletu, wersje podbite; snapshot (produkt
  dodany po starcie nie jest objęty); `RUNNING` → `INTERRUPTED` po starcie; walidacja definicji (`400`).
- Pomiar na pełnych danych: najpopularniejsza wartość słownika (~23 tys. produktów) — czas, odpowiedzi listy
  i formularza w trakcie (SC-002/003).
