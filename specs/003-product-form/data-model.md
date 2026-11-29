# Data Model: 003 — formularz produktu

Bez zmian schematu: formularz korzysta z modelu i reguł ze specu 001. Nowe są modele wymiany (API)
i stan formularza.

## Produkt do formularza (`ProductDetails`, odczyt)

| Pole | Źródło | Uwagi |
|---|---|---|
| id, ean, name, status | `product.*` | |
| version | `product.version` | wraca w `PUT` (research R2) |
| categoryId, categoryPath | `product.category_id`, `category.full_name_path` | |
| requiredFilled, requiredTotal, modifiedAt | `product.*` | po zapisie — aktualne |
| attributes | `product_attribute_value` + `dictionary_value.value` | lista `{attributeId, values[]}`; wartość: `text` / `number` (tekst dziesiętny) / `bool` / `dictValueId` + `label` |

## Definicja pola (`AttributeField`, odczyt)

`attributeId`, `code`, `name`, `type` (`TEXT`/`NUMBER`/`BOOLEAN`/`DICTIONARY`), `multiValue`, `required`
(wymagany gdziekolwiek na ścieżce — 001 FR-005), `dictionaryId`. Kolejność: wymagane, opcjonalne;
w grupach po nazwie.

## Żądanie zapisu (`ProductSaveRequest`)

| Pole | Reguły (backend = źródło prawdy; front dubluje format) |
|---|---|
| version | tylko `PUT`; ≠ bieżąca → `409` |
| ean | EAN-13 z cyfrą kontrolną, unikalny |
| name | niepusta, ≤ 255 |
| categoryId | istniejąca kategoria-liść |
| status | `DRAFT` / `ACTIVE`; ACTIVE wymaga kompletu |
| attributes | `{attributeId: [wartości]}` — tylko atrybuty kategorii; liczby jako tekst; puste pomijane |

Mapowanie na istniejący `ProductCommand` (001) 1:1.

## Stan formularza (front)

```
{ ean, name, categoryId, status, attributes: Record<attributeId, string[]> }
```

Jedna postać dla wszystkich typów (tekst; liczba jako tekst z kropką lub przecinkiem; `"true"`/`"false"`;
id wartości słownika). Wartości atrybutów spoza bieżącej kategorii **zostają w stanie** do zapisu
(powrót do poprzedniej kategorii je przywraca) — do żądania trafiają tylko atrybuty bieżącej kategorii.

## Podgląd zmiany kategorii (front)

`removed = { atrybut: wartości }` dla atrybutów z wypełnionymi wartościami w stanie, których nie ma
w definicjach nowej kategorii. Pusty → brak ostrzeżenia.

## Dodanie wartości słownika

Żądanie `{value}` → odpowiedź `{id, value, created}` (data-model 001: `dictionary_value`, normalizacja
i unikalność bez zmian).
