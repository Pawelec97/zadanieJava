# Wydajność

[← README](../README.md)

Wszystko mierzone na pełnym wolumenie z treści zadania: **200 000 produktów, 500 kategorii, 300 atrybutów,
50 000 wartości słownika, 3 889 184 wartości atrybutów** (baza 519 MB), PostgreSQL 16 w docker compose (WSL2).

## Zapytania listy — `EXPLAIN ANALYZE`

Skrypt: [`002-list.sql`](context/explain/002-list.sql), pełny wynik:
[`002-list-output.txt`](context/explain/002-list-output.txt). Czas wykonania w bazie (rozgrzany cache):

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

## Formularz i zmiana masowa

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

## Start i generator danych

Czysty start w WSL2: generator (migracja `V2`, `COPY`) 54–58 s, aplikacja gotowa po 65–72 s. Kolejne starty
ok. 5 s (Flyway: „Schema is up to date”). Szczegóły pomiarów: [`readme-notes.md`](context/readme-notes.md).

Rozkład wygenerowanych danych: drzewo o głębokości do 6 poziomów z liśćmi na 5 różnych poziomach; wartości
słownika według rozkładu Zipfa (1% najczęstszych wartości to 68,6% użyć); 30% szkiców, z czego 80% niekompletnych;
25 236 EAN-ów z zerem na początku.
