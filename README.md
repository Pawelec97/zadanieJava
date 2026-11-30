# Katalog produktów

Panel katalogu produktów sklepu internetowego: drzewo kategorii z dziedziczonymi atrybutami, lista z filtrami
na 200 000 produktów, dynamiczny formularz z równoczesną edycją i zmiana masowa w tle. Niezmiennik zadania —
**produkt `ACTIVE` zawsze ma komplet wymaganych atrybutów swojej kategorii (z odziedziczonymi)** — jest
pilnowany w jednym miejscu w domenie, niezależnie od ścieżki zmiany.

Stack: Java 21, Spring Boot 3, PostgreSQL 16, Flyway · React + TypeScript, Vite, Mantine, TanStack Query,
React Hook Form + zod · JUnit 5 + Testcontainers, Vitest.

## Spis treści
1. [Uruchomienie](#1-uruchomienie)
2. [Architektura i kluczowe decyzje](#2-architektura-i-kluczowe-decyzje)
3. [Wydajność](#3-wydajność)
4. [Uproszczenia i co dalej](#4-uproszczenia-i-co-dalej)
5. [Praca z AI](#5-praca-z-ai)

---

## 1. Uruchomienie

```bash
docker compose up --build
```

| Adres | Co |
|---|---|
| http://localhost:3000 | aplikacja (nginx: front + proxy `/api` do backendu — bez CORS) |
| http://localhost:8080/api/... | API backendu bezpośrednio |
| localhost:5432 | PostgreSQL (`catalog` / `catalog`) |

- **Pierwszy start generuje pełny wolumen danych** (~1 min: generator 54–58 s, gotowość po 65–72 s w WSL2).
  W tym czasie front pokazuje „Trwa ładowanie danych…” i sam ponawia zapytania. Kolejne starty — ok. 5 s
  (Flyway: „Schema is up to date”).
- Generator ma stałe ziarno — każdy czysty start daje identyczny zbiór (powtarzalne wyniki `EXPLAIN`).
- Ponowne wygenerowanie danych: `docker compose down -v && docker compose up --build`.

**Testy** (Testcontainers wymaga Dockera; na Windows uruchamiane w WSL):

```bash
cd backend && ./mvnw test      # 94 testy, w tym integracyjne na prawdziwym PostgreSQL 16
cd frontend && npm test        # Vitest: reguły formularza i parametry listy
```

### Struktura

```
backend/   Spring Boot — pakiety: category, attribute, dictionary, product, bulk, generator
frontend/  React — lista (ProductListPage), formularz (ProductFormPage), zmiana masowa (BulkUpdateModal, BulkJobPage)
specs/     specyfikacje, plany i listy zadań 001–004 (Spec Kit) — źródło decyzji szczegółowych
docs/context/  decyzje, pułapki, notatki z pomiarów, skrypt i wynik EXPLAIN ANALYZE
```

---

## 2. Architektura i kluczowe decyzje

Monolit z podziałem na pakiety domenowe — bez modułów Maven, portów i adapterów: przy tej skali dodatkowe warstwy
kosztowałyby więcej, niż dają. Szczegółowe uzasadnienia są w `specs/00X-*/research.md`.

### Model danych

```
category (id, parent_id, path, full_name_path, is_leaf)        -- materialized path '/1/5/23/'
attribute (id, code, name, type, multi_value, dictionary_id)   -- TEXT / NUMBER / BOOLEAN / DICTIONARY
category_attribute (category_id, attribute_id, required)
dictionary (id, name) · dictionary_value (id, dictionary_id, value, normalized_value)
product (id, ean, name, category_id, status, version, modified_at, required_filled, required_total)
product_attribute_value (product_id, attribute_id, value_text | value_num | value_bool | dict_value_id)
bulk_job (definicja, status, liczniki) · bulk_job_item (job_id, product_id, result, reason)
```

| Decyzja | Wybór | Rozważane alternatywy i dlaczego nie |
|---|---|---|
| Wartości atrybutów | **EAV z typowanymi kolumnami** + CHECK „dokładnie jedna kolumna”; wielowartościowe = wiele wierszy | JSONB + GIN — traci FK do słownika i typowanie; filtr „wydawnictwo X” i zmiana masowa są tańsze na wierszach |
| Drzewo kategorii | **materialized path** jako tekst `'/1/5/23/'` (kolacja `C`) + `LIKE 'prefiks%'` po zwykłym indeksie UNIQUE | closure table (więcej zapisu przy edycji drzewa), rekurencyjne CTE (koszt przy każdym zapytaniu), `ltree` (dodatkowe rozszerzenie bez zysku tutaj) |
| Atrybuty dziedziczone | liczone jednym zapytaniem: przodek = kategoria, której `path` jest prefiksem; „wymagany gdziekolwiek na ścieżce” (`bool_or`) | kopiowanie przypisań do potomków — rozjazd przy edycji |
| Kompletność | **liczona przy zapisie** (`required_filled/required_total` w `product`) | liczenie przy odczycie listy — `GROUP BY` po 4 mln wierszy na każdej stronie |
| Produkty tylko w liściach | tak — walidacja w domenie | dowolny węzeł — niejednoznaczne atrybuty, trudniejsza kompletność |
| Słownik | **współdzielony**, atrybut wskazuje słownik; `UNIQUE (dictionary_id, normalized_value)` | słownik per atrybut — duplikacja tych samych wartości (np. wydawcy) |
| EAN | `varchar(13)` + cyfra kontrolna w domenie i CHECK w bazie | liczba — gubi zera wiodące (25 236 EAN-ów w danych zaczyna się od 0) |

### Niezmiennik ACTIVE — jedna ścieżka zapisu

`ProductService.save` (`product/ProductService.java`) jest **jedynym** miejscem zapisu produktu: formularz,
zmiana kategorii i zmiana masowa wołają tę samą metodę. W jednej transakcji: walidacja (`ProductValidator` — czysta
funkcja, zbiera wszystkie błędy naraz), wartości, kompletność, `modified_at` i wersja.

- `isFilled` (`AttributeValueRules`): `false` i `0` są uzupełnione; `""`, same białe znaki, `null` i pusta lista — nie.
  Ta sama reguła w generatorze i na froncie (z testami na te same przypadki).
- Każdy zapis wartości aktualizuje wiersz `product` — wartości są w osobnej tabeli, więc bez tego `@Version` nie
  chroniłby przed konfliktem na samych atrybutach.
- Druga linia obrony w bazie: `CHECK (status <> 'ACTIVE' OR required_filled = required_total)`.
- Test niezmiennika na całej wygenerowanej bazie i po każdej operacji zmiany masowej.

### Lista produktów

| Decyzja | Wybór | Alternatywy |
|---|---|---|
| Zapytanie | **ręcznie składany SQL** (`NamedParameterJdbcTemplate`), 1:1 z tym, co mierzy `EXPLAIN ANALYZE`; wartości zawsze jako parametry, kolumna sortowania tylko z enuma | jOOQ (codegen dla jednego zapytania — za drogo), JPA Specifications (mniej kontroli nad planem) |
| Filtr słownikowy | `EXISTS` po indeksie `(attribute_id, dict_value_id, product_id)` | `JOIN` — wielowartościowy atrybut mnoży wiersze |
| Wyszukiwanie | 13 cyfr → EAN dokładnie; 7–12 cyfr → prefiks EAN (zakres po indeksie UNIQUE); inaczej fragment nazwy (≥ 3 znaki) przez `pg_trgm` | Elasticsearch — patrz [rozdział 4](#4-uproszczenia-i-co-dalej) |
| Sortowanie | zawsze z `id` jako tiebreakerem (stabilna kolejność między stronami) | |
| Paginacja | OFFSET + dokładny `count(*)` — numery stron i link do konkretnej strony | keyset — brak skoku na stronę N; zmierzone, że OFFSET wystarcza |
| Stan listy | **parametry adresu** (react-router, `replace` przy wpisywaniu frazy) — F5 i wysłany link dają ten sam widok; nieprawidłowe parametry → łagodny fallback z informacją | localStorage — nie da się wysłać linku |

### Formularz i równoczesna edycja

- Pola budowane z definicji atrybutów kategorii (z odziedziczonymi), typ pola wg typu atrybutu; słownik z
  podpowiedziami z API (debounce, limit 20) — słownik ma 50 000 wartości i nie jest ładowany w całości.
- **Optymistyczne blokowanie**: wersja odczytana przy otwarciu formularza jedzie w treści `PUT`; inna niż bieżąca →
  `409` ProblemDetail. Wpisane dane zostają w formularzu, „Wczytaj aktualną wersję” po potwierdzeniu.
  Prawdziwy wyścig dwóch zapisów (ta sama wersja w tej samej chwili) łapie `@Version` — test z dwoma wątkami.
  Alternatywa `ETag`/`If-Match` (412) — więcej ceremonii po obu stronach bez zysku dla jednego klienta.
- **Zmiana kategorii**: wartości atrybutów spoza nowej kategorii są **usuwane przy zapisie**; formularz wcześniej
  pokazuje listę wartości, które znikną, a powrót do poprzedniej kategorii przed zapisem je przywraca.
  Produkt ACTIVE musi mieć komplet nowej kategorii w tym samym zapisie, inaczej błędy przy polach; świadome
  przejście na DRAFT w tym samym zapisie jest dozwolone. System nigdy sam nie zdejmuje statusu.
- **Dodanie wartości słownika** z formularza: normalizacja (NFC, zwinięte białe znaki, trim, małe litery) +
  `INSERT … ON CONFLICT DO NOTHING` + odczyt — wartość równa istniejącej po normalizacji zwraca istniejącą pozycję,
  także przy dwóch równoczesnych dodaniach.
- Backend jest źródłem prawdy walidacji (błędy per pole jako ProblemDetail); front dubluje format i wymagalność
  (zod) tylko dla wygody.

### Zmiana masowa

| Decyzja | Wybór | Alternatywy |
|---|---|---|
| Mechanizm | **job w tabeli** (`bulk_job` + `bulk_job_item`), poller `@Scheduled` podejmuje najstarszy `PENDING` (`FOR UPDATE SKIP LOCKED`); `POST` → `202` z id, front odpytuje status | Kafka, Spring Batch — tabela daje status, postęp i raport „za darmo”, bez nowej infrastruktury |
| Zbiór produktów | **snapshot id przy starcie** — dla „wszystkie spełniające filtry” jednym `INSERT … SELECT` z tym samym WHERE co lista | przesyłanie id z frontu (25 tys. id przez sieć), filtr przy przetwarzaniu (ruchomy cel) |
| Zapis | **`ProductService.save` per produkt, każdy we własnej transakcji** — ta sama walidacja co formularz | metoda partiowa (szybsza, ale druga ścieżka zapisu = ryzyko rozjazdu reguły ACTIVE); zmierzone, że nie jest potrzebna |
| Atomowość | **częściowy sukces z raportem** — liczniki: zmienione / pominięte per powód / nieudane, z przykładami | wszystko albo nic — jeden niekompletny produkt blokowałby 25 tys. |
| Atrybut spoza kategorii | pominięty z powodem `ATTRIBUTE_NOT_IN_CATEGORY` | dodanie mimo to — łamie model |
| Wyczyszczenie wymaganego w ACTIVE | pominięty z powodem `REQUIRED_FOR_ACTIVE`, status bez zmian; DRAFT czyszczone normalnie | zdjęcie na DRAFT — system po cichu wycofuje produkty ze sklepu |
| Atrybut wielowartościowy | **zastąp** wszystkie wartości (okno operacji o tym ostrzega) | „dodaj do istniejących” — dalszy krok |
| Równoczesna edycja | operacja stosuje wartość do aktualnego stanu produktu i podbija wersję — formularz otwarty wcześniej dostaje `409`; kolizja w tej samej chwili → jedno ponowienie, potem „zmieniony równolegle” | |
| Restart | `RUNNING` przy starcie → `INTERRUPTED` z dotychczasowymi wynikami; przy zamykaniu aplikacji worker kończy produkt i zapisuje wyniki części partii | wznawianie — patrz rozdział 4 |

Na liście: zaznaczanie wierszy (zostaje przy zmianie strony i sortowania, zmiana filtra czyści je z informacją),
„Zaznacz wszystkie spełniające filtry (N)”, okno z podsumowaniem „Ustawisz X = Y dla N produktów”, strona statusu
`/bulk-jobs/:id` (przetrwa odświeżenie) i menu „Ostatnie operacje”.

### Generator danych

- **Migracja Java Flyway `V2`** — wykonuje się raz, gotowość aplikacji = dane załadowane, przerwanie = rollback
  i ładowanie od nowa. Alternatywy: `ApplicationRunner` (trzeba samemu pilnować idempotencji), skrypt SQL
  (trudny realistyczny rozkład).
- **`COPY FROM STDIN`** strumieniowo, id z liczników + `setval`, indeksy pod listę w `V3`/`V4` **po** danych,
  `ANALYZE` na koniec. Alternatywa: JDBC batch z `reWriteBatchedInserts` — prostszy, ale ~4 mln wierszy
  wartości to wąskie gardło startu, a `COPY` jest najszybszą drogą ładowania w PostgreSQL.
- Realistyczny rozkład: nierówne drzewo (głębokość do 6, liście na 5 poziomach), Zipf dla wartości słownika
  (top 1% wartości = 68,6% użyć), 30% DRAFT (z czego 80% niekompletnych), EAN-y z zerem wiodącym, część
  tekstów z samych spacji (sprawdza `isFilled` na prawdziwych danych).

### Testy

Tam, gdzie jest ryzyko, na prawdziwym PostgreSQL (Testcontainers — H2 ma inną semantykę):

| Obszar | Test |
|---|---|
| Niezmienniki wygenerowanych danych (0 ACTIVE bez kompletu, produkty tylko w liściach, zgodność kompletności) | `GeneratedDataInvariantsIT` |
| Reguła ACTIVE, produkty tylko w liściach, `isFilled`, EAN | `ProductServiceIT`, `AttributeValueRulesTest`, `Ean13Test` |
| API formularza, zmiana kategorii, `409`, **wyścig dwóch zapisów** (jeden `200`, jeden `409`) | `ProductApiIT` |
| Filtry, sortowanie, paginacja listy | `ProductListQueryIT` |
| Słownik: normalizacja, duplikaty, **równoczesne dodanie tej samej wartości** | `DictionaryNormalizerTest`, `DictionaryServiceIT` |
| Podpowiedzi słownika (dopasowanie, znaki specjalne we frazie) | `AttributeValuesIT` |
| **Zmiana masowa**: mieszane kategorie, ACTIVE/DRAFT, zastąpienie, snapshot, konflikt z formularzem, restart | `BulkJobIT` |
| Front: reguły formularza (kompletność, liczby z przecinkiem, payload), parametry listy | Vitest |

---

## 3. Wydajność

Wszystko mierzone na pełnym wolumenie z treści zadania: **200 000 produktów, 500 kategorii, 300 atrybutów,
50 000 wartości słownika, 3 889 184 wartości atrybutów** (baza 519 MB), PostgreSQL 16 w docker compose (WSL2).

### Zapytania listy — `EXPLAIN ANALYZE`

Skrypt: [`docs/context/explain/002-list.sql`](docs/context/explain/002-list.sql), pełny wynik:
[`002-list-output.txt`](docs/context/explain/002-list-output.txt). Czas wykonania w bazie (rozgrzany cache):

| Przypadek | Strona 1 | Licznik | Plan (najważniejsze) |
|---|---|---|---|
| Brak filtrów (200 000) | 0,4 ms | 18 ms | `Index Scan Backward ix_product_modified_id` + LIMIT; licznik: Index Only Scan |
| Największa kategoria główna (69 884) | 0,7 ms | 11 ms | skan indeksu daty + semi-join kategorii; licznik: Index Only Scan `ix_product_category` |
| Najpopularniejsza wartość słownika (23 068) | 7,6 ms | 34 ms | skan indeksu daty + semi-join; licznik: Index Only Scan `ix_pav_attribute_dict_value_product` |
| Rzadka wartość słownika (1 produkt) | 0,07 ms | 0,02 ms | Index Only Scan indeksu częściowego |
| Fraza częsta „kar” (3 921) | 7,0 ms | 3,8 ms | Bitmap Index Scan `ix_product_name_trgm` + top-N sort |
| Fraza rzadka „karomi” (19) | 0,6 ms | 0,4 ms | jw. |
| EAN dokładny / prefiks 7 cyfr | 0,03 / 0,02 ms | — | Index Scan `product_ean_key` (prefiks jako zakres) |
| Kategoria + DRAFT + wartość słownika | 23 ms | 21 ms | Hash Semi Join po indeksie słownikowym + top-N sort |
| Strona 100, brak filtrów | 4,8 ms | — | ten sam indeks, OFFSET 4 950 |
| Strona 100, największa kategoria, po nazwie | 10,7 ms | — | Index Scan `ix_product_name_id` |
| **Strona 100, najpopularniejsza wartość, po nazwie** | **64 ms** (najgorszy) | — | 23 068 wierszy → top-N heapsort |
| Podpowiedzi słownika (25 000 wartości), „ka” | 5,6 ms | — | Seq Scan + top-N |

Indeksy: `ix_product_modified_id (modified_at, id)`, `ix_product_name_id (name, id)`, GIN `ix_product_name_trgm`,
`ix_product_category`, częściowy `ix_pav_attribute_dict_value_product (attribute_id, dict_value_id, product_id)`,
UNIQUE na `product.ean` i `category.path` (kolacja `C` — ten sam indeks obsługuje `LIKE 'prefiks%'`).
Żadnego indeksu „na zapas” — każdy odpowiada zmierzonemu zapytaniu. End-to-end przez nginx: 10–180 ms.

Obserwacje z planów:
- planer **niedoszacowuje popularnych wartości słownika** (szacunek 1 618 vs faktyczne 23 068 — rozkład Zipfa)
  i trafień trigramowych (20 vs 3 921) — przy większym wolumenie `SET STATISTICS` na `dict_value_id`;
- najdroższy jest głęboki OFFSET przy szerokim filtrze i sortowaniu niezgodnym z indeksem — tu weszłaby keyset
  pagination.

### Formularz i zmiana masowa

| Operacja | Czas | Wymaganie ze specyfikacji |
|---|---|---|
| Odczyt produktu (23 atrybuty) / definicje pól kategorii | ~5 ms / ~7 ms | ≤ 1 s |
| Zapis produktu z pełną walidacją | ~44 ms | ≤ 1 s |
| Podpowiedzi słownika (25 000 wartości) | ~15 ms | ≤ 300 ms |
| Przyjęcie zmiany masowej na 23 068 produktów (walidacja + snapshot) | 0,9 s | ≤ 2 s |
| Przetworzenie 23 068 produktów (~4,5 ms/produkt, postęp co ~2 s) | **103 s** | ≤ 5 min |
| Lista / zapis formularza **w trakcie** zmiany masowej | ~30 ms / 27 ms | ≤ 1 s |

Krótkie transakcje (jeden produkt) sprawiają, że zmiana masowa nie blokuje pracy innych; dlatego wolniejsza,
ale jedyna ścieżka zapisu przez `ProductService.save` wystarcza i nie trzeba było jej optymalizować.

---

## 4. Uproszczenia i co dalej

### Infrastruktura, której świadomie nie ma
Nie dodałem jej, bo przy tej skali kosztuje więcej, niż daje. Wprowadziłbym ją, gdy:
- **Elasticsearch / OpenSearch** — wyszukiwanie pełnotekstowe z polską odmianą, literówkami, synonimami, facetami
  z licznikami, miliony produktów. Jako read model zasilany zdarzeniami / CDC; Postgres zostaje źródłem prawdy.
- **Kafka** — gdy inne systemy (sklep, wyszukiwarka, marketplace’y) potrzebują zdarzeń `ProductActivated` /
  `ProductChanged` — z transactional outbox. Nie jako kolejka zmiany masowej: tabela daje status i raport.
- **Redis** — cache drzewa kategorii i definicji atrybutów przy wielu instancjach (przy jednej — Caffeine).

### Model i edycja definicji
- **Brak edycji drzewa kategorii i definicji atrybutów** — powstają w generatorze. Przy edycji: atrybut można
  oznaczyć jako wymagany dopiero, gdy nie ma ACTIVE bez wartości (ścieżka: opcjonalny → zmiana masowa → wymagany);
  przeniesienie poddrzewa = przepisanie `path` i przeliczenie kompletności produktów w poddrzewie.
- **Redefinicja atrybutu na dziecku może tylko zaostrzać** (opcjonalny → wymagany) — pilnowane w generatorze
  i testem na całej bazie, nie w API.
- **Tylko EAN-13** — EAN-8 / GTIN-14 to ten sam algorytm cyfry kontrolnej, inne długości.
- **Generator jako migracja** wykonuje się raz — po zmianie jego logiki trzeba `down -v`.

### Lista
- **Sortowanie po nazwie w kolacji bazy** (`en_US.utf8`), nie wg polskiej normy — dalej kolacja ICU `pl-x-icu`
  w indeksie i `ORDER BY`.
- **Dokładny licznik i OFFSET** — przy milionach produktów: licznik szacowany („ponad 10 000”) i keyset
  pagination po `(sort, id)`.
- **Jedna para (atrybut, wartość) w filtrze słownikowym** — kilka par to kolejne `EXISTS` na tym samym indeksie.
- **`pg_trgm` bez odmiany słów i literówek** — patrz Elasticsearch.
- **Filtr kategorii jako wyszukiwalna lista pełnych ścieżek** (~500) zamiast drzewa.
- **Link do widoku to filtr, nie migawka** — kolega zobaczy aktualne wyniki, nie te z chwili wysłania.

### Formularz
- **Konflikt bez podglądu różnic i scalania** — dane użytkownika zostają, ale scalenie jest ręczne. Dalej: podgląd
  „Twoje / aktualne” per pole albo automatyczne scalanie zmian w różnych polach.
- **Brak historii zmian, usuwania produktów i informacji „kto zmienił”** (brak logowania). Historia jako tabela
  audytu w tej samej transakcji co zapis.
- **Nieużywane wartości słownika zostają** (np. dodane z porzuconego formularza) — sprzątanie okresowe albo moderacja.
- **Id z przerwami** — Hibernate rezerwuje pulę 50 id na start (`allocationSize`); cecha optymalizacji, nie błąd.

### Zmiana masowa
- **Kolejka w tabeli, jeden worker.** `SKIP LOCKED` już teraz nie pozwala dwóm instancjom podjąć tej samej operacji,
  ale przy wielu instancjach restart jednej oznaczałby jako przerwane operacje innych — wtedy dzierżawa
  (`locked_by`, `heartbeat_at`) zamiast „`RUNNING` po starcie = przerwana”.
- **Przerwana operacja nie jest wznawiana** (snapshot i wyniki zostają, więc wznowienie to powrót pozycji
  `result IS NULL` do kolejki) **ani cofana** (wymagałoby zapisu poprzednich wartości).
- **Twarde zabicie procesu** (`kill -9`, awaria) może zostawić do 499 produktów zmienionych bez wyniku w raporcie —
  wyniki zapisywane są partiami po 500. Pełna zgodność: wynik w tej samej transakcji co produkt (+1 zapytanie na
  produkt). Zwykłe zatrzymanie (`docker compose stop`/`restart`) zapisuje wyniki — sprawdzone.
- **Tylko „zastąp”** dla wielowartościowych — „dodaj do istniejących” / „usuń wartość” to dalszy krok.
- **Raport: liczniki per powód i 5 przykładów** — pełna lista jest w `bulk_job_item` (eksport CSV — dalszy krok);
  brak sprzątania starych operacji.
- **Ręczne zaznaczenie żyje w stanie strony** — przeładowanie je czyści (filtry zostają w adresie).

### Inne
- Front nie odróżnia „ładowanie danych” od „backend nie działa” (oba to 502/504 z nginx) — produkcyjnie osobny
  status ładowania / readiness probe.
- Liczby przesyłane jako tekst dziesiętny (bez utraty precyzji `numeric(19,4)` w JS).
- Brak strojenia PostgreSQL w kontenerze (`shared_buffers`, `work_mem`) — domyślne ustawienia wystarczyły.

---

## 5. Praca z AI

**Narzędzia:** Claude Code (agent w repozytorium) i GitHub Spec Kit 1.4.6 (Spec-Driven Development).

**Proces** — dla każdej z czterech części (`specs/001`–`004`):
1. `specify` — CO i DLACZEGO, bez technologii (na podstawie treści zadania);
2. `clarify` — pytania agenta o niejasności, **odpowiedzi moje** (zapisane w sekcji Clarifications każdej specyfikacji);
3. `plan` — kluczowe decyzje architektoniczne podejmowałem ja (tabela w `docs/context/decisions.md`), agent je
   rozpisywał w `research.md`, `data-model.md` i kontraktach API;
4. `tasks` → implementacja małymi porcjami: każda porcja kończy się zielonymi testami i commitem, review robiłem na
   historii, a uwagi szły kolejnym commitem `fix(...)` (stąd niespłaszczona historia).

Ramą była **konstytucja projektu** (`.specify/memory/constitution.md`): niezmiennik ACTIVE w jednym miejscu,
backend źródłem prawdy walidacji, pomiary na pełnych danych, testy tam, gdzie ryzyko, prostota ponad abstrakcje.
Agent miał też w `CLAUDE.md` twarde zasady (m.in. zakaz `saveAll` przy dużych wolumenach, N+1, `isFilled`
z `!value`, abstrakcji „na przyszłość”).

**Gdzie się sprawdziło:** szybkie rozpisanie wariantów decyzji z konsekwencjami, kod powtarzalny (mapowania,
kontrolery, formularze), testy integracyjne z przygotowaniem danych, pomiary `EXPLAIN ANALYZE` i weryfikacja
w przeglądarce według `quickstart.md` każdej części.

**Gdzie trzeba było pilnować / poprawiać:**
- **Testy automatyczne nie złapały błędu przy restarcie** zmiany masowej: dopiero ręczny `docker compose restart`
  w trakcie operacji pokazał 279 produktów zmienionych, ale nieuwzględnionych w raporcie. Poprawka w osobnym
  commicie `fix(bulk)`; ryzyko przy twardym zabiciu procesu opisane wyżej zamiast ukrywane.
- Agent ma skłonność do „rozwiązań na zapas” (dodatkowe indeksy, metoda partiowa zapisu) — zasada: najpierw pomiar,
  potem ewentualnie commit `perf`. Pomiary pokazały, że żadna z tych optymalizacji nie była potrzebna.
- Szczegóły środowiska (Windows + WSL): np. skrypt pomocniczy zapisał pliki w złym kodowaniu (cp1250 zamiast UTF-8)
  — zmiany cofnięte i zrobione ponownie.

**Zasada:** każdy wygenerowany fragment przeczytany i zrozumiany przed commitem — na rozmowie odpowiadam za każdą
linijkę. Katalogi `.specify/` i `.claude/skills/` wygenerował `specify init` (narzędzie, nie kod rozwiązania);
moje treści to konstytucja i katalog `specs/`.
