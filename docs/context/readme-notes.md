# Notatki z pomiarów i weryfikacji

Materiał roboczy: pomiary, weryfikacje i uproszczenia zapisywane na bieżąco w trakcie pracy (29–30.11).
Na ich podstawie powstały [`docs/wydajnosc.md`](../wydajnosc.md) i [`docs/uproszczenia.md`](../uproszczenia.md);
tam jest wersja ostateczna. Kilka drobnych uproszczeń opisanych tylko tutaj (np. wyścig na EAN, błąd bazy
w trakcie zapisu partii) nie trafiło do dokumentacji.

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

## Lista produktów (spec 002) — EXPLAIN ANALYZE na pełnych danych, 2026-11-29
Skrypt: `docs/context/explain/002-list.sql`, pełny wynik: `docs/context/explain/002-list-output.txt`
(drugi przebieg, rozgrzany cache; PostgreSQL 16 w compose, WSL2). Czasy z bazy (`Execution Time`):

| Przypadek | Strona 1 | Licznik | Plan (najważniejsze) |
|---|---|---|---|
| Brak filtrów (200 000) | 0,4 ms | 18 ms | `Index Scan Backward ix_product_modified_id` + LIMIT; licznik: Index Only Scan |
| Największa kategoria główna (69 884) | 0,7 ms | 11 ms | skan indeksu daty, filtr kategorii przez semi-join; licznik: kategorie z `path LIKE` → Index Only Scan `ix_product_category` |
| Najpopularniejsza wartość słownika (23 068) | 7,6 ms | 34 ms | strona: skan indeksu daty + semi-join; licznik: Index Only Scan `ix_pav_attribute_dict_value_product` |
| Rzadka wartość (1 produkt) | 0,07 ms | 0,02 ms | Index Only Scan indeksu częściowego → 1 produkt |
| Fraza częsta „kar” (3 921) | 7,0 ms | 3,8 ms | Bitmap Index Scan `ix_product_name_trgm` + top-N sort |
| Fraza rzadka „karomi” (19) | 0,6 ms | 0,4 ms | jw. |
| EAN dokładny / prefiks 7 cyfr | 0,03 / 0,02 ms | — | Index Scan `product_ean_key` (prefiks jako zakres) |
| Kategoria + DRAFT + wartość | 23 ms | 21 ms | Hash Semi Join po indeksie słownikowym + top-N sort |
| Strona 100, brak filtrów | 4,8 ms | — | ten sam skan indeksu, OFFSET 4 950 |
| Strona 100, największa kategoria, po nazwie | 10,7 ms | — | Index Scan `ix_product_name_id` |
| Strona 100, najpopularniejsza wartość, po nazwie | **64 ms** (najgorszy) | — | 23 068 wierszy → top-N heapsort |
| Podpowiedzi, słownik 25 000, „ka” | 5,6 ms | — | Seq Scan słownika (~25 000 wierszy) + top-N |

- Wszystkie przypadki daleko poniżej progów (SC-001: 1 s, SC-003: 2 s, SC-002: 300 ms) — **bez commitów
  `perf`**; nie dodawałem indeksów „na zapas” (konstytucja V).
- Obserwacje na przyszłość:
  - planer **niedoszacowuje popularnych wartości słownika** (szacunek 1 618 wierszy vs 23 068 — rozkład Zipfa)
    i trafień trigramowych (20 vs 3 921); przy większym wolumenie: `ALTER TABLE … SET STATISTICS` dla
    `product_attribute_value.dict_value_id` albo statystyki rozszerzone;
  - najdroższy jest głęboki OFFSET przy szerokim filtrze + sortowaniu niezgodnym z indeksem (8c) — tu
    wchodzi keyset pagination albo indeks `(attribute_id, dict_value_id)` + sortowanie po stronie produktów;
  - podpowiedzi to Seq Scan po 25 000 wierszy (5,6 ms); przy setkach tysięcy wartości — GIN trigram na
    `dictionary_value.normalized_value`.
- Czas end-to-end przez nginx (curl): strona + licznik 10–180 ms, w zależności od przypadku.
- Walidacja od zera (quickstart 002): `down -v && up --build` → gotowe po 67 s (4 migracje); link ze
  wszystkimi filtrami, sortowaniem i stroną daje identyczny widok po F5 i w nowej karcie; wynik
  kombinacji filtrów (14 338) zgodny z niezależnym zapytaniem SQL (JOIN + DISTINCT).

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

## Uproszczenia i co dalej (spec 002)
- **Sortowanie po nazwie w kolacji bazy (`en_US.utf8`)** — polskie litery w pobliżu bazowych, ale nie
  wg polskiej normy. Dalej: kolacja ICU `pl-x-icu` w indeksie `(name COLLATE "pl-x-icu", id)` i w `ORDER BY`.
- **Dokładny licznik** (osobny `count(*)`, max 34 ms przy 200 tys.). Przy milionach produktów: szacunek
  z `EXPLAIN` / statystyk albo „ponad 10 000” dla szerokich filtrów.
- **Paginacja OFFSET** — numery stron i link do strony; koszt rośnie z głębokością (najgorszy przypadek
  64 ms na stronie 100). Dla eksportu / nieskończonego scrolla: keyset po `(sort, id)`.
- **Jedna para (atrybut, wartość) w filtrze słownikowym.** Kilka par = kilka `EXISTS` (AND) albo
  `IN (…)` dla wielu wartości jednego atrybutu (OR); ten sam indeks częściowy.
- **Wyszukiwanie fragmentu nazwy przez `pg_trgm`** — bez odmiany słów, synonimów i literówek. Elasticsearch
  (lub OpenSearch) jako read model dopiero przy wyszukiwaniu pełnotekstowym z polską fleksją i facetami;
  Postgres zostaje źródłem prawdy.
- **Filtr kategorii jako wyszukiwalna lista pełnych ścieżek** (~500) zamiast drzewa — szybciej w użyciu
  i w budowie; drzewo z rozwijaniem gałęzi to dalszy krok UI.
- **Front nie odróżnia „brak dopasowań” od „wybrana wartość jest jedyną podpowiedzią”** w filtrze
  słownikowym — kosmetyka do poprawy.
- **Statystyki planera** niedoszacowują popularnych wartości słownika (rozkład Zipfa) — przy większym
  wolumenie `SET STATISTICS` na `product_attribute_value.dict_value_id`.

## Formularz produktu (spec 003) — pomiar i weryfikacja 2026-11-29
- Czasy przez nginx na pełnych danych (produkt z 23 atrybutami): odczyt produktu ~5 ms, definicje pól
  kategorii ~7 ms, zapis z walidacją ~44 ms, podpowiedzi słownika (25 000) ~15 ms (SC-001–004: ≤ 1 s / 300 ms).
- Sprawdzone w przeglądarce: edycja z listy i powrót z filtrami; kompletność na żywo (false liczone jako
  uzupełnione); ACTIVE bez kompletu blokowany na froncie bez wysyłki; nowy produkt → adres edycji;
  duplikat EAN z serwera przy polu; konflikt w dwóch kartach (dane zostają, „Wczytaj aktualną wersję”);
  zmiana kategorii z listą usuwanych wartości i powrót bez zmian; „Dodaj” wartość słownika i wariant
  istniejącej; ostrzeżenie o niezapisanych zmianach; nieistniejący produkt.
- Testy: `ProductApiIT` (13, w tym prawdziwy wyścig dwóch `PUT` → jeden 200, jeden 409), Vitest reguł formularza.

## Uproszczenia i co dalej (spec 003)
- **Konflikt bez podglądu różnic i scalania** — użytkownik kopiuje swoje zmiany i wczytuje aktualną wersję.
  Dalej: podgląd „Twoje / aktualne” per pole albo automatyczne scalanie zmian w różnych polach.
- **Brak informacji „kto zmienił”** — brak logowania (zadanie); z logowaniem: `modified_by` w produkcie.
- **Nieużywane wartości słownika zostają** (dodane z porzuconego formularza) — sprzątanie zadaniem
  okresowym (wartości bez odwołań starsze niż N dni) albo moderacja słownika.
- **Brak historii zmian i usuwania produktów** — poza zakresem; historia jako tabela audytu zasilana
  w tej samej transakcji co zapis (albo zdarzenia + outbox, gdy potrzebne innym systemom).
- **Id z przerwami** — Hibernate rezerwuje pulę 50 id na start backendu (`allocationSize`), więc po
  restarcie id „przeskakują” (np. 200001 → 200051). To cecha optymalizacji, nie błąd.
- **„Zmienione” liczone z treści formularza**, nie z flagi React Hook Form — pola kategorii, do której
  użytkownik tylko zajrzał, nie są zmianą (powrót do poprzedniej kategorii = brak zmian).
- **Front dubluje walidację formatu i wymagalności** (zod), reguły wymagające bazy — tylko backend;
  przy rozjechaniu reguł rozstrzyga backend, a jego błędy trafiają do pól.

## Zmiana masowa (spec 004) — pomiar i weryfikacja 2026-11-30
- Pełne dane, `docker compose` (WSL). Najpopularniejsza wartość słownika: 23 068 produktów.
  Przyjęcie operacji (walidacja + snapshot `INSERT … SELECT`) **0,9 s** (SC-001: ≤ 2 s); przetworzenie
  **103 s** (~4,5 ms/produkt, ~11 zapytań na produkt przez `ProductService.save`; SC-002: ≤ 5 min),
  postęp co 500 produktów (~2 s). W trakcie: lista ~30 ms, zapis formularza produktu spoza operacji 27 ms (SC-003).
  Metoda partiowa (zapis wielu produktów naraz) niepotrzebna — zostaje jedna ścieżka zapisu.
- Sprawdzone w przeglądarce: zaznaczenie 3 produktów z dwóch stron przetrwało zmianę strony i sortowania;
  zmiana filtra czyści je z informacją; „Zaznacz wszystkie spełniające filtry (6 278)” → okno z podsumowaniem
  i ostrzeżeniem o zastąpieniu wartości wielowartościowej; start → strona statusu; raport z powodem
  „atrybut nie należy do kategorii” i przykładami; „Ostatnie operacje” na liście.
- Testy: `BulkJobIT` (11): mieszane kategorie, ACTIVE/DRAFT przy wyczyszczeniu wymaganego, zastąpienie
  wielowartościowego, kompletność DRAFT, konflikt formularza otwartego przed operacją, snapshot, ręczny wybór,
  `400` przed startem, `RUNNING → INTERRUPTED` po restarcie.
- Restart w trakcie (`docker compose restart backend` przy ~4 500/23 068): status „przerwana” z dotychczasowymi
  wynikami, pozostałe pozycje nieprzetworzone, kolejna operacja startuje normalnie. Pierwsza próba pokazała lukę:
  279 produktów z partii w toku było zapisanych, a w raporcie nieprzetworzonych (wyniki zapisywane raz na partię).
  Poprawka: przy zamykaniu aplikacji worker kończy bieżący produkt i zapisuje wyniki zrobionej części partii,
  scheduler czeka na to do 5 s — po poprawce 0 takich produktów. Twarde zabicie procesu (`kill -9`, awaria)
  nadal może zostawić do 499 produktów zmienionych bez wyniku; pełna zgodność wymagałaby zapisu wyniku w tej
  samej transakcji co produkt (kosztem jednego zapytania na produkt).

## Uproszczenia i co dalej (spec 004)
- **Kolejka w tabeli, jeden worker** (`@Scheduled` + `FOR UPDATE SKIP LOCKED`). Przy wielu instancjach SKIP LOCKED
  już nie da podjąć tej samej operacji dwa razy, ale operacje szłyby równolegle i restart jednej instancji
  oznaczałby jako przerwane operacje innych — wtedy dzierżawa (`locked_by`, `heartbeat_at`) zamiast
  „RUNNING po starcie = przerwana”. Kafka/kolejka zewnętrzna — gdy operacje mają zasilać inne systemy
  albo skala wymaga rozproszenia przetwarzania; przy jednym Postgresie tabela wystarcza.
- **Przerwana operacja nie jest wznawiana** — snapshot i wyniki zostają, więc wznowienie to tylko powrót do
  `PENDING` (pozycje `result IS NULL`). Poza zakresem, jak cofanie operacji (wymagałoby zapisu poprzednich wartości).
- **Brak trybu „dodaj do istniejących”** dla wielowartościowych — tylko „zastąp” (decyzja 11).
- **Błąd bazy w trakcie zapisu partii** zostawia operację w `RUNNING` do restartu (wtedy „przerwana”).
- **Raport bez pełnej listy** — liczniki per powód i 5 przykładów; pełna lista jest w `bulk_job_item`
  (eksport CSV — kolejny krok). Brak sprzątania starych operacji i autora operacji (brak logowania).
- **Zaznaczenie ręczne żyje w stanie strony** — przeładowanie strony je czyści (filtry zostają w adresie).

## Praca z AI
- Praca metodą SDD z GitHub Spec Kit 1.4.6. Katalogi `.specify/` (skrypty, szablony, konfiguracja)
  i `.claude/skills/` wygenerował `specify init`; nie są kodem autora i nie podlegają ocenie.
  Własne treści autora: `.specify/memory/constitution.md` i katalog `specs/`.

## Weryfikacja od zera po zmianach generatora — 2026-11-30 23:02
Commity `b47b26f` i `211587e` (30.11 22:07–22:32) zmieniły generator: nazwy z tematycznych list słów zamiast
sylab, unikalne nazwy atrybutów. Ziarno jest to samo, ale zbiór danych jest inny niż w pomiarach powyżej.
- `docker compose down -v && up --build`: migracje 69,9 s (generator 64 s), aplikacja gotowa po 74 s.
  Pomiar zawyżony, bo równolegle szły testy backendu.
- Testy backendu: 95, bez błędów.
- Dane: 200 000 produktów, 500 kategorii, 300 atrybutów, 50 000 wartości słownika, **3 638 763** wartości
  atrybutów (było 3 889 184); baza 524 MB; 30,0% szkiców; 25 236 EAN-ów z zerem na początku;
  0 aktywnych produktów bez kompletu.
- Najczęstsza para (atrybut, wartość): atrybut 112, wartość 49831, **11 239** produktów (było 23 068).
  Strona 100 posortowana po nazwie: **43,6 ms** (było 64 ms), licznik 16 ms.
- Fraza „kar”: 6 719 produktów (było 3 921); „karomi”: 0 (było 19).
- Przeglądarka: link z frazą, sortowaniem i stroną odtwarza widok; formularz produktu i powrót na listę
  z zachowanymi filtrami działają; brak błędów w konsoli.
- **Do zrobienia:** skrypt `explain/002-list.sql` ma identyfikatory i frazy ze starego zbioru, a
  `docs/wydajnosc.md` i pomiar zmiany masowej (103 s na 23 068 produktach) opisują stare dane.

## Podział backendu na warstwy — 2026-11-30 23:49 – 2026-12-01 00:21
Decyzja „Struktura backendu” w `decisions.md`. Commity od `3c984dd` do `2d4ec99`.
- Każdy obszar (`product`, `category`, `attribute`, `dictionary`, `bulk`) ma warstwy `web`, `web/dto`, `web/mapper`
  (MapStruct 1.6.3), `service` (interfejs + `Impl`), `repository` (Spring Data JPA do zapisu, `Jdbc…Repository`
  z interfejsem do ręcznego SQL), `domain`. Wspólne w `common`: `ValidationException` (zastąpił
  `ListParametersException` i `ProductValidationException`), `NotFoundException`, `SqlLike`, `ApiExceptionHandler`.
- Przy okazji: `BulkJobService` rozbity na serwis i `JdbcBulkJobRepository` (cały SQL zmiany masowej, także
  workera); warunek `WHERE` listy wydzielony do `ProductFilterSql`, wspólnego dla listy i zmiany masowej;
  `ProductValidator.checkValue` przyjmuje typ atrybutu, więc zmiana masowa nie buduje sztucznego
  `EffectiveAttributeDefinition`; atrybuty czytane z `@EntityGraph` (słownik w tym samym zapytaniu, bo
  `open-in-view: false`).
- Zmiany zachowania API (kształt JSON bez zmian):
  - `detail` odpowiedzi 400 to zawsze „Validation failed” (frontend czyta tylko `errors`);
  - `PUT` nieistniejącego produktu: 404 z serwisu, bez dodatkowego zapytania w kontrolerze;
  - zlecenie zmiany masowej z `clear: true` i błędną liczbą w `value` dostaje 400 `WRONG_TYPE` (wcześniej
    wartość była ignorowana).
- Weryfikacja: 95 testów backendu bez błędów po każdym commicie (`mvn clean test` w WSL);
  `docker compose up -d --build` na istniejących danych: start 7,5 s, Flyway bez migracji, brak błędów w logach.
  Smoke test API przez nginx: lista (200 000, fraza „kar” 6 719), 400 z `errors`, kategorie (500) i pola
  formularza, atrybuty (300, 65 słownikowych), podpowiedzi i etykieta wartości, 404, `PUT` 200 → 409 starą wersją,
  zmiana masowa na 1 produkcie do `DONE` z raportem. Przeglądarka: lista, formularz, strona operacji; konsola czysta.
- Skutki uboczne na danych deweloperskich: operacja zmiany masowej nr 1 (produkt 1, ta sama wartość
  atrybutu 175), podbite wersje produktów 1 i 10994. `down -v && up` przywraca dane generatora.
- **Do zrobienia:** pomiar zmiany masowej (103 s) i zapisu formularza (44 ms) sprzed podziału — ścieżka zapisu
  idzie teraz przez repozytoria Spring Data; liczby zapytań i czasów nie mierzyłem ponownie.
