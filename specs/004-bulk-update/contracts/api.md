# Contract: API zmiany masowej

## `POST /api/bulk-jobs`

```json
{ "attributeId": 30, "value": { "dictValueId": 49251 }, "selection": { "filter": "categoryId=2&status=DRAFT" } }
{ "attributeId": 1, "clear": true, "selection": { "productIds": [12, 345, 678] } }
```

- `202` `{ "id": 7, "status": "PENDING", "total": 23068 }` — przyjęta, przetwarzanie w tle.
- `400` `errors`: `attributeId` (`NOT_FOUND`), `value` (`REQUIRED`, `WRONG_TYPE`, `TOO_MANY_DECIMALS`,
  `NUMBER_TOO_LARGE`, `TOO_LONG`, `DICTIONARY_VALUE_NOT_ALLOWED`), `selection` (`EMPTY`, `REQUIRED`), błędy kryteriów
  listy jak w 002 (`q`, `categoryId`, …).

## `GET /api/bulk-jobs/{id}`

```json
{
  "id": 7, "status": "RUNNING", "attributeId": 30, "attributeName": "Kaśćra Neusfave",
  "value": { "dictValueId": 49251, "label": "Katiusra Anraść" }, "clear": false, "selection": "FILTER",
  "total": 23068, "processed": 12000, "changed": 11950, "skipped": 50, "failed": 0,
  "createdAt": "…", "startedAt": "…", "finishedAt": null,
  "reasons": [
    { "result": "SKIPPED", "reason": "REQUIRED_FOR_ACTIVE", "count": 50,
      "examples": [ { "id": 123, "name": "Karomi Tosa" } ] }
  ]
}
```

`404` — brak operacji.

## `GET /api/bulk-jobs?limit=5`

Ostatnie operacje (najnowsze pierwsze): `[{ id, status, attributeName, total, processed, createdAt }]`.

## `GET /api/attributes` (bez `type`)

Wszystkie atrybuty (do wyboru w zmianie masowej): `[{ id, code, name, type, multiValue, dictionaryId }]`;
z `?type=DICTIONARY` — jak w 002.
