# Data Model: 002 — lista produktów

Lista tylko czyta model ze specu 001 (`specs/001-data-model-and-generator/data-model.md`). Nowe są:
migracja z indeksami pod listę oraz modele odczytu (bez nowych tabel).

## Migracja `V4__list_indexes.sql`

| Indeks | Na | Po co |
|---|---|---|
| `CREATE EXTENSION pg_trgm` | — | operator klasy `gin_trgm_ops` |
| `ix_product_name_trgm` | `product USING gin (name gin_trgm_ops)` | fraza nazwy `ILIKE '%…%'` (FR-004) |
| `ix_product_name_id` | `product (name, id)` | sortowanie po nazwie z tiebreakerem (FR-011/012) |
| `ix_product_modified_id` | `product (modified_at, id)` | domyślne sortowanie (FR-003) |

Już istnieją (001): UNIQUE `product.ean` (EAN dokładny i zakres-prefiks), UNIQUE `category.path`
z kolacją `C` (poddrzewo), `ix_product_category`, częściowy
`ix_pav_attribute_dict_value_product (attribute_id, dict_value_id, product_id)`.
Po migracji: `ANALYZE product`. Dodatkowe indeksy tylko po pomiarze (research R8) — jako `perf`.

## Model odczytu: wiersz listy (`ProductListItem`)

| Pole | Źródło | Uwagi |
|---|---|---|
| id | `product.id` | |
| name | `product.name` | |
| ean | `product.ean` | tekst — zera wiodące |
| categoryPath | `category.full_name_path` | zdenormalizowane w 001 — bez N+1 |
| status | `product.status` | `DRAFT` / `ACTIVE` |
| requiredFilled, requiredTotal | `product.required_filled`, `product.required_total` | liczone przy zapisie (001) |
| modifiedAt | `product.modified_at` | ISO-8601 UTC |

## Kryteria listy (`ProductListCriteria`)

| Pole | Typ | Reguły (walidacja backendu → 400 ProblemDetail) |
|---|---|---|
| q | tekst, opcjonalny | trim; same spacje = brak; cyfry: 13 → EAN, 7–12 → prefiks, inaczej fraza nazwy ≥ 3 znaki; > 13 cyfr → błąd parametru |
| categoryId | liczba, opcjonalna | istniejąca kategoria (dowolny węzeł) |
| status | `DRAFT` / `ACTIVE`, opcjonalny | |
| attributeId + valueId | liczby, opcjonalne, razem | atrybut typu `DICTIONARY`; wartość z jego słownika |
| sort | `modifiedAt` / `name` | domyślnie `modifiedAt` |
| dir | `asc` / `desc` | domyślnie `desc` dla `modifiedAt`, `asc` dla `name` |
| page | liczba ≥ 1 | domyślnie 1; poza zakresem → pusta strona + `total` |
| size | 25 / 50 / 100 | domyślnie 50 |

Te same kryteria (bez strony) wykorzysta zmiana masowa „wszystkie spełniające filtry” (spec 004).

## Podpowiedź wartości słownika (`DictionaryValueOption`)

`id`, `value` (postać do wyświetlania) — dla atrybutu słownikowego, fraza ≥ 2 znaki, maks. 20.

## Kategoria do filtra (`CategoryOption`)

`id`, `fullNamePath`, `leaf` — wszystkie ~500, posortowane po `full_name_path`.
