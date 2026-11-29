# Contract: API formularza produktu

JSON, prefiks `/api`. Błędy jako `application/problem+json` (ProblemDetail); `400` ma `errors`
(pole → kod), jak w 002.

## `GET /api/products/{id}`

```json
{
  "id": 1234, "ean": "0012345678905", "name": "Karomi Tosa", "status": "DRAFT",
  "version": 3, "categoryId": 23, "categoryPath": "Kaleto > Romi",
  "requiredFilled": 7, "requiredTotal": 9, "modifiedAt": "2026-11-29T18:00:00Z",
  "attributes": [
    { "attributeId": 5, "values": [ { "dictValueId": 1017, "label": "Znakoro" } ] },
    { "attributeId": 8, "values": [ { "number": "12.5" } ] },
    { "attributeId": 9, "values": [ { "bool": false } ] },
    { "attributeId": 1, "values": [ { "text": "Kowalski" }, { "text": "Nowak" } ] }
  ]
}
```

`404` — produkt nie istnieje.

## `GET /api/categories/{id}/attributes`

```json
[ { "attributeId": 5, "code": "attr_005", "name": "Producent", "type": "DICTIONARY",
    "multiValue": false, "required": true, "dictionaryId": 1 } ]
```

`404` — kategoria nie istnieje.

## `POST /api/products` / `PUT /api/products/{id}`

```json
{
  "version": 3,
  "ean": "0012345678905", "name": "Karomi Tosa", "categoryId": 23, "status": "ACTIVE",
  "attributes": {
    "5": [ { "dictValueId": 1017 } ],
    "8": [ { "number": "12.5" } ],
    "9": [ { "bool": false } ],
    "1": [ { "text": "Kowalski" }, { "text": "Nowak" } ]
  }
}
```

(`version` tylko w `PUT` — research R2, decyzja D1.)

- `201` (POST) / `200` (PUT) → treść jak `GET /api/products/{id}` (nowa wersja, kompletność, data).
- `400` → `errors`: `ean` (`INVALID`, `DUPLICATE`), `name` (`REQUIRED`, `TOO_LONG`), `categoryId`
  (`NOT_FOUND`, `NOT_LEAF`), `status` (`REQUIRED`), `attributes.<kod>` (`REQUIRED_FOR_ACTIVE`, `WRONG_TYPE`,
  `TOO_MANY_DECIMALS`, `NUMBER_TOO_LARGE`, `TOO_LONG`, `SINGLE_VALUE`, `DICTIONARY_VALUE_NOT_ALLOWED`),
  `attributes.<id>` (`ATTRIBUTE_NOT_IN_CATEGORY`) — kody z `ProductValidator` (001).
- `404` → `PUT` nieistniejącego produktu.
- `409` → wersja nieaktualna:

```json
{ "type": "about:blank", "title": "Conflict", "status": 409,
  "detail": "Product was changed by someone else. Reload the current version." }
```

## `POST /api/attributes/{id}/values`

```json
{ "value": "  wydawnictwo   ZNAK " }
```

→ `201` `{ "id": 88, "value": "Wydawnictwo Znak", "created": true }` dla nowej albo `200` z `created: false`
i postacią istniejącą. `400` — pusta lub > 255 znaków, atrybut nie słownikowy; `404` — atrybut nie istnieje.

Podpowiedzi — bez zmian: `GET /api/attributes/{id}/values?q=` (002).
