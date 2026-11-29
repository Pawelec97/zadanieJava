# Data Model: 004 — zmiana masowa

## Migracja `V5__bulk_jobs.sql`

### bulk_job

| Kolumna | Typ | Reguły |
|---|---|---|
| id | bigint PK | sekwencja `bulk_job_seq` (JDBC, `nextval`) |
| status | varchar(12) | `PENDING` / `RUNNING` / `DONE` / `INTERRUPTED` (CHECK) |
| attribute_id | bigint FK → attribute | |
| clear_value | boolean | true = „wyczyść wartość” |
| value_text, value_num numeric(19,4), value_bool, dict_value_id FK | | ustawiana wartość — jak w `product_attribute_value`; dokładnie jedna przy `clear_value = false`, żadna przy `true` (CHECK) |
| selection | varchar(8) | `MANUAL` / `FILTER` |
| filter_query | varchar(2000) | kryteria listy (dla `FILTER`, do wyświetlenia) |
| total, processed, changed, skipped, failed | integer | liczniki; `processed = changed + skipped + failed` (CHECK) |
| created_at, started_at, finished_at | timestamptz | |

### bulk_job_item

| Kolumna | Typ | Reguły |
|---|---|---|
| job_id | bigint FK → bulk_job ON DELETE CASCADE | PK (job_id, product_id) |
| product_id | bigint FK → product ON DELETE CASCADE | snapshot przy starcie |
| result | varchar(8) null | `CHANGED` / `SKIPPED` / `FAILED`; null = nieprzetworzony |
| reason | varchar(40) null | kod: `ATTRIBUTE_NOT_IN_CATEGORY`, `REQUIRED_FOR_ACTIVE`, kody `ProductValidator`, `CONCURRENT_MODIFICATION`, `UNEXPECTED` |

Indeks: `(job_id, result, reason)` — raport (`GROUP BY`) i kolejna partia (`result IS NULL`).

## Przejścia statusu

`PENDING → RUNNING → DONE`; `RUNNING → INTERRUPTED` (restart aplikacji). Kolejka: jeden `RUNNING` naraz.

## Definicja operacji (żądanie)

`attributeId`, `value` (`ValueJson` jak w 003 — `text`/`number`/`bool`/`dictValueId`) albo `clear: true`,
`selection`: `{ "productIds": [...] }` albo `{ "filter": "<parametry listy jak w 002>" }`.

## Raport (odczyt)

`id, status, attributeId, attributeName, value (z etykietą), clear, selection, total, processed, changed, skipped,
failed, createdAt, startedAt, finishedAt, reasons: [{ result, reason, count, examples: [{id, name}] }]`.
