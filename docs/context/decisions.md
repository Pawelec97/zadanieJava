# Decyzje: stack, model danych, ADR

## Stack i alternatywy
| Obszar | Wybór | Rozważana alternatywa |
| --- | --- | --- |
| Backend | Spring Boot 3, Java 21, Flyway | Kotlin, Quarkus |
| Zapisy | JPA z `@Version` | czysty JDBC |
| Wersja w zapisie z formularza | **✅ pole `version` w treści `PUT`**, konflikt → `409` ProblemDetail | `ETag`/`If-Match` (412) |
| Zapytanie listy | **✅ NamedParameterJdbcTemplate** (dynamiczny SQL 1:1 z EXPLAIN) | jOOQ (codegen — za drogo dla 1 zapytania), JPA Specifications |
| Wartości atrybutów | EAV z typowanymi kolumnami | JSONB + GIN (traci FK do słownika) |
| Drzewo kategorii | materialized path (`ltree` albo `path LIKE 'x/%'`) | closure table, rekurencyjne CTE |
| Wyszukiwanie nazwy | `pg_trgm` + indeks GIN; EAN dokładnie | Elasticsearch |
| Zmiana masowa | tabela `bulk_job` + worker w aplikacji | Kafka, Spring Batch |
| Frontend | Vite, TanStack Query, React Hook Form + zod | Redux, Formik |
| Stan listy | parametry URL przez **✅ react-router** (`useSearchParams`, `replace` przy wpisywaniu) | localStorage (nie da się wysłać linku), własny hook na `history` |
| Testy | JUnit + Testcontainers, Vitest | H2 (inna semantyka niż Postgres) |

## Model (szkic)
```
category (id, parent_id, path, full_name_path)                 -- materialized path + ścieżka do wyświetlania
attribute (id, code, name, type, multi_value, dictionary_id)
category_attribute (category_id, attribute_id, required)
dictionary (id, name)
dictionary_value (id, dictionary_id, value, normalized_value)  -- UNIQUE (dictionary_id, normalized_value)
product (id, ean UNIQUE, name, category_id, status, version, modified_at,
         required_filled, required_total)                       -- kompletność liczona przy zapisie
product_attribute_value (id, product_id, attribute_id,
         value_text, value_num, value_bool, dict_value_id)      -- wielowartościowe = wiele wierszy
bulk_job (id, status, attribute_id, value, total, processed, succeeded, skipped, failed,
          created_at, finished_at)
bulk_job_item (job_id, product_id, result, reason)             -- snapshot ID na starcie
```

Indeksy pod zapytania listy (do weryfikacji `EXPLAIN ANALYZE`):
- `product.name` — GIN `gin_trgm_ops`; `product.ean` — unique
- `category.path` — pod filtr poddrzewa
- `product_attribute_value (attribute_id, dict_value_id, product_id)` — filtr „wydawnictwo X”
- `product (name, id)`, `product (modified_at, id)` — sortowanie

## Decyzje do ADR (propozycje — Paweł potwierdza)
| Decyzja | Opcje | Propozycja |
| --- | --- | --- |
| Wartości atrybutów przy zmianie kategorii | usuń / ukryj i zachowaj / odmów zmiany | **✅ usuń przy zapisie**; UI wcześniej pokazuje, co zniknie; brak historii → README |
| Aktywny produkt po zmianie kategorii | odmów / wymuś uzupełnienie / zdejmij na DRAFT | **✅ wymuś uzupełnienie w tym samym zapisie, inaczej odmów** (błędy per pole); świadome przejście na DRAFT dozwolone w tym samym zapisie |
| Nowy wymagany atrybut w kategorii z aktywnymi produktami | blokada / kaskada na DRAFT | **✅ poza zakresem** (brak edycji kategorii); README: najpierw opcjonalny → bulk → wymagany, blokada dopóki jest ACTIVE bez wartości |
| Produkt tylko w liściu drzewa? | tylko liść / dowolny węzeł | **✅ tylko liść** — walidacja w domenie; ograniczenie przy edycji drzewa (poza zakresem) → README |
| Słownik per atrybut czy współdzielony | per atrybut / współdzielony | **✅ współdzielony**, atrybut wskazuje słownik; UNIQUE (dictionary_id, normalized_value) |
| Bulk: wyczyszczenie wymaganego pola na ACTIVE | odrzuć per produkt / zdejmij na DRAFT | **✅ odrzuć per produkt z powodem** (`REQUIRED_FOR_ACTIVE`); DRAFT-y czyszczone normalnie |
| Bulk: atrybut wielowartościowy | zastąp / dodaj / tryb do wyboru | **✅ zastąp** (DELETE + INSERT w transakcji batcha); „dodaj/usuń” jako dalszy krok → README |
| Bulk: atrybut nie istnieje w kategorii produktu | pomiń / dodaj mimo to | **✅ pomiń z powodem** (`ATTRIBUTE_NOT_IN_CATEGORY`); opcjonalnie UI pokazuje tylko pasujące atrybuty |
| Atomowość zmiany masowej | wszystko albo nic / częściowy sukces | **✅ częściowy sukces z raportem** — batche w osobnych transakcjach, snapshot ID, liczniki per powód |
| Mechanizm generatora | migracja Java Flyway / ApplicationRunner / skrypt SQL | **✅ migracja Java Flyway (`V2`)** — idempotencja, gotowość po załadowaniu, rollback przy przerwaniu; indeksy w `V3` po danych |
| Ładowanie danych generatora | `COPY` / JDBC batch | **✅ `COPY FROM STDIN`** strumieniowo (CopyManager); ID z liczników + `setval`; `ANALYZE` na koniec |
| Losowość generatora | stałe ziarno / losowe | **✅ stałe ziarno** w konfiguracji — powtarzalne `EXPLAIN` w README i testy |
| Uruchamianie testów z Testcontainers | WSL / kontener Maven / Docker TCP dla Windows | **✅ WSL**: JDK 21 w WSL + Maven Wrapper; bez H2 |
| Zapis w jobie bulk | `ProductService.save` per produkt / metoda partiowa | **✅ `ProductService.save` per produkt, każdy we własnej transakcji** — jedna ścieżka zapisu, częściowy sukces, krótkie blokady; partiowa jako `perf`, jeśli > 5 min / 25 tys. |
| Uruchamianie joba bulk | poller `@Scheduled` / `@Async` po commicie | **✅ poller `@Scheduled(fixedDelay)`** podejmuje PENDING; `POST` → 202 + id, front polluje status; wiele instancji (`SKIP LOCKED`) → README |
| Paginacja | OFFSET / keyset | **✅ OFFSET** (numery stron, link do strony); koszt głębokich stron i COUNT(*) zmierzony EXPLAIN ANALYZE → README |
| Postać ścieżki kategorii | tekst + `LIKE` / `ltree` | **✅ tekst `'/1/5/23/'` + `LIKE 'prefiks%'`**, indeks `text_pattern_ops`; separatory na obu końcach |
| Przechowywanie wartości | EAV / JSONB | **✅ EAV z typowanymi kolumnami** — FK do słownika, CHECK „dokładnie jedna kolumna”, tani filtr i bulk |

## Infrastruktura, której świadomie nie ma (do README)
- **Elasticsearch** — przy pełnotekstowym wyszukiwaniu z polską odmianą, literówkach, facetach z licznikami,
  milionach produktów. Wtedy jako read model; Postgres zostaje źródłem prawdy (zasilanie zdarzeniami/CDC).
- **Kafka** — gdy inne systemy (sklep, wyszukiwarka, marketplace’y) potrzebują zdarzeń `ProductActivated`/`ProductChanged`;
  z transactional outbox. Nie jako kolejka do bulka — job w tabeli daje status i raport za darmo.
- **Redis** — cache drzewa kategorii i definicji atrybutów przy wielu instancjach. Przy jednej instancji wystarczy Caffeine.
- Formuła: „nie dodałem X, bo przy tej skali kosztuje więcej, niż daje; wprowadziłbym go, gdy pojawi się Y”.
