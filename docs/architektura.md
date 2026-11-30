# Architektura i kluczowe decyzje

[← README](../README.md)

Monolit z podziałem na pakiety domenowe — bez modułów Maven, portów i adapterów: przy tej skali dodatkowe warstwy
kosztowałyby więcej, niż dają. Szczegółowe uzasadnienia są w `specs/00X-*/research.md`.

**Spis treści:** [Model danych](#model-danych) · [Niezmiennik ACTIVE](#niezmiennik-active) ·
[Lista produktów](#lista-produktów) · [Formularz i równoczesna edycja](#formularz-i-równoczesna-edycja) ·
[Zmiana masowa](#zmiana-masowa) · [Generator danych](#generator-danych) · [Testy](#testy)

## Model danych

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

## Niezmiennik ACTIVE

Jedna ścieżka zapisu dla wszystkich zmian produktu.

`ProductService.save` (`product/ProductService.java`) jest **jedynym** miejscem zapisu produktu: formularz,
zmiana kategorii i zmiana masowa wołają tę samą metodę. W jednej transakcji: walidacja (`ProductValidator` — czysta
funkcja, zbiera wszystkie błędy naraz), wartości, kompletność, `modified_at` i wersja.

- `isFilled` (`AttributeValueRules`): `false` i `0` są uzupełnione; `""`, same białe znaki, `null` i pusta lista — nie.
  Ta sama reguła w generatorze i na froncie (z testami na te same przypadki).
- Każdy zapis wartości aktualizuje wiersz `product` — wartości są w osobnej tabeli, więc bez tego `@Version` nie
  chroniłby przed konfliktem na samych atrybutach.
- Druga linia obrony w bazie: `CHECK (status <> 'ACTIVE' OR required_filled = required_total)`.
- Test niezmiennika na całej wygenerowanej bazie i po każdej operacji zmiany masowej.

## Lista produktów

| Decyzja | Wybór | Alternatywy |
|---|---|---|
| Zapytanie | **ręcznie składany SQL** (`NamedParameterJdbcTemplate`), 1:1 z tym, co mierzy `EXPLAIN ANALYZE`; wartości zawsze jako parametry, kolumna sortowania tylko z enuma | jOOQ (codegen dla jednego zapytania — za drogo), JPA Specifications (mniej kontroli nad planem) |
| Filtr słownikowy | `EXISTS` po indeksie `(attribute_id, dict_value_id, product_id)` | `JOIN` — wielowartościowy atrybut mnoży wiersze |
| Wyszukiwanie | 13 cyfr → EAN dokładnie; 7–12 cyfr → prefiks EAN (zakres po indeksie UNIQUE); inaczej fragment nazwy (≥ 3 znaki) przez `pg_trgm` | Elasticsearch — patrz [uproszczenia](uproszczenia.md#infrastruktura-której-świadomie-nie-ma) |
| Sortowanie | zawsze z `id` jako tiebreakerem (stabilna kolejność między stronami) | |
| Paginacja | OFFSET + dokładny `count(*)` — numery stron i link do konkretnej strony | keyset — brak skoku na stronę N; zmierzone, że OFFSET wystarcza |
| Stan listy | **parametry adresu** (react-router, `replace` przy wpisywaniu frazy) — F5 i wysłany link dają ten sam widok; nieprawidłowe parametry → łagodny fallback z informacją | localStorage — nie da się wysłać linku |

## Formularz i równoczesna edycja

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

## Zmiana masowa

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
| Restart | `RUNNING` przy starcie → `INTERRUPTED` z dotychczasowymi wynikami; przy zamykaniu aplikacji worker kończy produkt i zapisuje wyniki części partii | wznawianie — patrz [uproszczenia](uproszczenia.md#zmiana-masowa) |

Na liście: zaznaczanie wierszy (zostaje przy zmianie strony i sortowania, zmiana filtra czyści je z informacją),
„Zaznacz wszystkie spełniające filtry (N)”, okno z podsumowaniem „Ustawisz X = Y dla N produktów”, strona statusu
`/bulk-jobs/:id` (przetrwa odświeżenie) i menu „Ostatnie operacje”.

## Generator danych

- **Migracja Java Flyway `V2`** — wykonuje się raz, gotowość aplikacji = dane załadowane, przerwanie = rollback
  i ładowanie od nowa. Alternatywy: `ApplicationRunner` (trzeba samemu pilnować idempotencji), skrypt SQL
  (trudny realistyczny rozkład).
- **`COPY FROM STDIN`** strumieniowo, id z liczników + `setval`, indeksy pod listę w `V3`/`V4` **po** danych,
  `ANALYZE` na koniec. Alternatywa: JDBC batch z `reWriteBatchedInserts` — prostszy, ale ~4 mln wierszy
  wartości to wąskie gardło startu, a `COPY` jest najszybszą drogą ładowania w PostgreSQL.
- Realistyczny rozkład: nierówne drzewo (głębokość do 6, liście na 5 poziomach), Zipf dla wartości słownika
  (top 1% wartości = 68,6% użyć), 30% DRAFT (z czego 80% niekompletnych), EAN-y z zerem wiodącym, część
  tekstów z samych spacji (sprawdza `isFilled` na prawdziwych danych).

## Testy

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
