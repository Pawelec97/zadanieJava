# Decyzje: stack, model danych

Materiał roboczy: decyzje podjęte przed implementacją i w jej trakcie. Wszystkie są zatwierdzone (✅). Zamiast
osobnych plików ADR uzasadnienia i odrzucone warianty opisuje [`docs/architektura.md`](../architektura.md).

## Stack i alternatywy
| Obszar | Wybór | Rozważana alternatywa |
| --- | --- | --- |
| Backend | Spring Boot 3, Java 21, Flyway | Kotlin, Quarkus |
| Zapisy | JPA z `@Version` | czysty JDBC |
| Wersja w zapisie z formularza | **✅ pole `version` w treści `PUT`**, konflikt → `409` ProblemDetail | `ETag`/`If-Match` (412) |
| Zapytanie listy | **✅ NamedParameterJdbcTemplate** (dynamiczny SQL 1:1 z EXPLAIN) | jOOQ (codegen za drogi dla jednego zapytania), JPA Specifications |
| Wartości atrybutów | EAV z typowanymi kolumnami | JSONB + GIN (traci FK do słownika) |
| Drzewo kategorii | **✅ materialized path jako tekst `'/1/5/23/'` + `path LIKE '/1/5/%'`** | `ltree`, closure table, rekurencyjne CTE |
| Wyszukiwanie nazwy | `pg_trgm` + indeks GIN; EAN dokładnie lub po początku (7–12 cyfr) | Elasticsearch |
| Zmiana masowa | tabela `bulk_job` + proces w tle w aplikacji | Kafka, Spring Batch |
| Frontend | Vite, TanStack Query, React Hook Form + zod, **✅ Mantine** | Redux, Formik, MUI |
| Stan listy | parametry URL przez **✅ react-router** (`useSearchParams`, `replace` przy wpisywaniu) | localStorage (nie da się wysłać linku), własny hook na `history` |
| Testy | JUnit + Testcontainers, Vitest | H2 (inna semantyka niż Postgres) |

## Model (stan faktyczny)
Pełny schemat: [`V1__schema.sql`](../../backend/src/main/resources/db/migration/V1__schema.sql)
i [`V5__bulk_jobs.sql`](../../backend/src/main/resources/db/migration/V5__bulk_jobs.sql). Opis:
[`docs/architektura.md`](../architektura.md#2-model-danych).
```
category (id, parent_id, name, path, full_name_path, is_leaf)  -- path z kolacją "C", UNIQUE
attribute (id, code, name, type, multi_value, dictionary_id)
category_attribute (category_id, attribute_id, required)
dictionary (id, name)
dictionary_value (id, dictionary_id, value, normalized_value)  -- UNIQUE (dictionary_id, normalized_value)
product (id, ean UNIQUE, name, category_id, status, version, modified_at,
         required_filled, required_total)                       -- CHECK: ACTIVE ⇒ komplet
product_attribute_value (id, product_id, attribute_id,
         value_text, value_num, value_bool, dict_value_id)      -- CHECK: dokładnie jedna wartość
bulk_job (id, status, attribute_id, clear_value, value_text, value_num, value_bool, dict_value_id,
          selection, filter_query, total, processed, changed, skipped, failed,
          created_at, started_at, finished_at)
bulk_job_item (job_id, product_id, result, reason)             -- lista produktów ustalona przy przyjęciu
```

Indeksy (każdy sprawdzony `EXPLAIN ANALYZE`, wyniki w [`docs/wydajnosc.md`](../wydajnosc.md)):
- `product.name`: GIN `gin_trgm_ops`; `product.ean`: unikalny;
- `category.path`: unikalny, kolacja `C`, obsługuje `LIKE 'prefiks%'` bez osobnego `text_pattern_ops`;
- `product (category_id)`: filtr kategorii;
- `product_attribute_value (attribute_id, dict_value_id, product_id) WHERE dict_value_id IS NOT NULL`:
  filtr „wydawnictwo X”;
- `product (name, id)`, `product (modified_at, id)`: sortowanie.

## Decyzje szczegółowe
| Decyzja | Opcje | Wybór |
| --- | --- | --- |
| Wartości atrybutów przy zmianie kategorii | usuń / ukryj i zachowaj / odmów zmiany | **✅ usuń przy zapisie**; UI wcześniej pokazuje, co zniknie; brak historii zmian opisany w uproszczeniach |
| Aktywny produkt po zmianie kategorii | odmów / wymuś uzupełnienie / zdejmij na DRAFT | **✅ wymuś uzupełnienie w tym samym zapisie, inaczej odmów** (błędy per pole); świadome przejście na DRAFT dozwolone w tym samym zapisie |
| Nowy wymagany atrybut w kategorii z aktywnymi produktami | blokada / kaskada na DRAFT | **✅ poza zakresem** (brak edycji kategorii); opis w uproszczeniach: najpierw opcjonalny → zmiana masowa → wymagany |
| Produkt tylko w liściu drzewa? | tylko liść / dowolny węzeł | **✅ tylko liść**, walidacja w domenie |
| Słownik per atrybut czy współdzielony | per atrybut / współdzielony | **✅ współdzielony**, atrybut wskazuje słownik; UNIQUE (dictionary_id, normalized_value) |
| Zmiana masowa: wyczyszczenie wymaganego pola na ACTIVE | odrzuć per produkt / zdejmij na DRAFT | **✅ odrzuć per produkt z powodem** (`REQUIRED_FOR_ACTIVE`); DRAFT-y czyszczone normalnie |
| Zmiana masowa: atrybut wielowartościowy | zastąp / dodaj / tryb do wyboru | **✅ zastąp**; „dodaj/usuń” jako dalszy krok |
| Zmiana masowa: atrybut spoza kategorii produktu | pomiń / dodaj mimo to | **✅ pomiń z powodem** (`ATTRIBUTE_NOT_IN_CATEGORY`) |
| Atomowość zmiany masowej | wszystko albo nic / częściowy sukces | **✅ częściowy sukces z raportem**: każdy produkt we własnej transakcji, wyniki i liczniki zapisywane partiami po 500 |
| Mechanizm generatora | migracja Java Flyway / ApplicationRunner / skrypt SQL | **✅ migracja Java Flyway (`V2`)**: wykonuje się raz, gotowość po załadowaniu, rollback przy przerwaniu; indeksy w `V3`/`V4` po danych |
| Ładowanie danych generatora | `COPY` / JDBC batch | **✅ `COPY FROM STDIN`** strumieniowo (CopyManager); id z liczników + `setval`; `ANALYZE` na koniec |
| Losowość generatora | stałe ziarno / losowe | **✅ stałe ziarno 42** w `application.yml`: powtarzalne `EXPLAIN` i testy |
| Uruchamianie testów z Testcontainers | WSL / kontener Maven / Docker TCP dla Windows | **✅ WSL**: JDK 21 w WSL + Maven Wrapper; bez H2 |
| Zapis w zmianie masowej | `ProductService.save` per produkt / metoda partiowa | **✅ `ProductService.save` per produkt, każdy we własnej transakcji**; metoda partiowa okazała się niepotrzebna (103 s na 23 068 produktów) |
| Uruchamianie zmiany masowej | poller `@Scheduled` / `@Async` po commicie | **✅ poller `@Scheduled(fixedDelay)`** bierze najstarszą `PENDING` (`FOR UPDATE SKIP LOCKED`); `POST` → 202 + id, front odpytuje status |
| Paginacja | OFFSET / keyset | **✅ OFFSET** (numery stron, link do strony); koszt zmierzony, najgorszy przypadek 64 ms |
| Postać ścieżki kategorii | tekst + `LIKE` / `ltree` | **✅ tekst `'/1/5/23/'` + `LIKE 'prefiks%'`**, unikalny indeks z kolacją `C`; separatory na obu końcach |
| Przechowywanie wartości | EAV / JSONB | **✅ EAV z typowanymi kolumnami**: FK do słownika, CHECK „dokładnie jedna kolumna”, tani filtr i zmiana masowa |
| ADR-y | osobne pliki `docs/adr/` / tabela decyzji | **✅ tabela decyzji z alternatywami** w [`docs/architektura.md`](../architektura.md) (decyzja z 30.11) |
| Struktura backendu | płaskie pakiety według funkcji / funkcja + warstwy / klasyczne warstwy na górze | **✅ funkcja + warstwy** (`web`, `web/dto`, `web/mapper`, `service`, `repository`, `domain`, wspólne w `common`); interfejsy serwisów i repozytoriów; MapStruct DTO ↔ domena; priorytet: czytelność (zmiana z 30.11) |
| Struktura frontendu | płaski `src/` / katalogi według ekranów | **✅ katalogi `list/`, `form/`, `bulk/`** (zmiana z 30.11) |

## Infrastruktura, której świadomie nie ma
Elasticsearch, Kafka i Redis: kiedy byłyby potrzebne, opisuje
[`docs/uproszczenia.md`](../uproszczenia.md#kafka-redis-i-elasticsearch).
