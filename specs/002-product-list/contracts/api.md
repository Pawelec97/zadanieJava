# Contract: API listy produktów

JSON, prefiks `/api` (nginx i Vite przekazują do backendu). Błędy walidacji: `400` jako
`application/problem+json` (ProblemDetail) z polem `errors` — mapa parametr → kod.

## `GET /api/products`

Parametry: `q`, `categoryId`, `status`, `attributeId`, `valueId`, `sort`, `dir`, `page`, `size`
(znaczenie i reguły — data-model.md „Kryteria listy”).

```json
{
  "items": [
    {
      "id": 1234,
      "name": "Karomi Tosa",
      "ean": "0012345678905",
      "categoryPath": "Kaleto > Romi > Sane",
      "status": "ACTIVE",
      "requiredFilled": 9,
      "requiredTotal": 9,
      "modifiedAt": "2026-10-03T12:30:00Z"
    }
  ],
  "page": 1,
  "size": 50,
  "total": 69884
}
```

`400` przykład:

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Invalid list parameters",
  "errors": { "q": "MIN_LENGTH_3", "size": "NOT_ALLOWED" }
}
```

Kody: `MIN_LENGTH_3`, `EAN_TOO_LONG`, `NOT_FOUND` (categoryId, attributeId, valueId),
`NOT_DICTIONARY_ATTRIBUTE`, `VALUE_NOT_IN_DICTIONARY`, `ATTRIBUTE_AND_VALUE_REQUIRED_TOGETHER`,
`NOT_ALLOWED` (sort, dir, size), `MIN_1` (page).

## `GET /api/categories`

```json
[ { "id": 1, "fullNamePath": "Kaleto", "leaf": false }, { "id": 23, "fullNamePath": "Kaleto > Romi", "leaf": true } ]
```

## `GET /api/attributes?type=DICTIONARY`

```json
[ { "id": 5, "code": "attr_005", "name": "Mila Tore", "dictionaryId": 1 } ]
```

## `GET /api/attributes/{id}/values?q=zna&limit=20`

`q` ≥ 2 znaki (po normalizacji), `limit` ≤ 20. Najpierw wartości zaczynające się od frazy.

```json
[ { "id": 1017, "value": "Znakoro" }, { "id": 88, "value": "Ozna Lita" } ]
```

`400`, gdy atrybut nie jest słownikowy lub `q` za krótkie; `404`, gdy atrybut nie istnieje.

## Front — parametry adresu strony

Te same nazwy co w `GET /api/products` (link = zapytanie). Front przed wywołaniem usuwa nieznane
lub nieaktualne parametry (np. kategoria spoza listy) i pokazuje krótką informację (FR-014); strona
poza zakresem → przekierowanie (`replace`) na ostatnią stronę.
