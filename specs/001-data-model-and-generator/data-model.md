# Data Model: 001 — model danych i generator

Schemat tworzony migracjami Flyway (`V1` schemat, `V2` generator, `V3` indeksy pomocnicze — zob.
research R3). Poniżej logiczny opis tabel, nie gotowe DDL. Wariant ścieżki kategorii zależy od
decyzji R2 (opisany wariant rekomendowany).

## category

| Kolumna | Typ | Reguły |
|---|---|---|
| id | bigint PK | sekwencja |
| parent_id | bigint FK → category, null | null = korzeń |
| name | varchar(255) | niepusta |
| path | varchar `COLLATE "C"` | `'/1/5/23/'` — id przodków i własne; unikalna; filtr poddrzewa `LIKE '<path>%'` (kolacja `C` → indeks UNIQUE obsługuje prefiks, bez osobnego `text_pattern_ops`) |
| full_name_path | varchar | `'Książki > Literatura > Kryminał'` — do wyświetlania |
| is_leaf | boolean | true, gdy brak dzieci; produkty tylko w liściach (FR-011) |

Brak edycji drzewa (poza zakresem) → `path`, `full_name_path`, `is_leaf` liczone raz w generatorze.

## attribute

| Kolumna | Typ | Reguły |
|---|---|---|
| id | bigint PK | |
| code | varchar(64) UNIQUE | |
| name | varchar(255) | |
| type | varchar(16) | `TEXT` / `NUMBER` / `BOOLEAN` / `DICTIONARY` (CHECK) |
| multi_value | boolean | |
| dictionary_id | bigint FK → dictionary, null | NOT NULL ⇔ type = `DICTIONARY` (CHECK) |

## category_attribute

| Kolumna | Typ | Reguły |
|---|---|---|
| category_id | bigint FK | PK (category_id, attribute_id) |
| attribute_id | bigint FK | |
| required | boolean | |

Reguła FR-005a (redefinicja tylko zaostrza): przypisanie opcjonalne nie może istnieć w poddrzewie
przypisania wymaganego. Sprawdzana w generatorze + test integracyjny na całej bazie (brak edycji
definicji w UI).

**Efektywne atrybuty liścia** (FR-005): przypisania dla wszystkich kategorii, których `path` jest
prefiksem ścieżki liścia, zgrupowane po `attribute_id`, `required = bool_or(required)`.
Jedno zapytanie, bez rekursji.

## dictionary / dictionary_value

| dictionary | Typ |
|---|---|
| id | bigint PK |
| name | varchar(255) UNIQUE |

| dictionary_value | Typ | Reguły |
|---|---|---|
| id | bigint PK | |
| dictionary_id | bigint FK | |
| value | varchar(255) | postać do wyświetlania z pierwszego dodania (FR-008) |
| normalized_value | varchar(255) | NFC, trim, zwinięte spacje, lower (R7) |
| | | **UNIQUE (dictionary_id, normalized_value)** |

## product

| Kolumna | Typ | Reguły |
|---|---|---|
| id | bigint PK | sekwencja |
| ean | varchar(13) UNIQUE | CHECK `^[0-9]{13}$`; cyfra kontrolna w domenie |
| name | varchar(255) | niepusta |
| category_id | bigint FK → category | kategoria-liść (domena) |
| status | varchar(8) | `DRAFT` / `ACTIVE` (CHECK) |
| version | bigint | `@Version`; podbijana przy każdej zmianie wartości (FR-018) |
| modified_at | timestamptz | aktualizowana przy każdej zmianie |
| required_filled | int | ≥ 0 |
| required_total | int | ≥ required_filled (CHECK) |

CHECK pomocniczy: `status <> 'ACTIVE' OR required_filled = required_total` — druga linia obrony
niezmiennika; źródłem prawdy i komunikatów per pole pozostaje domena (konstytucja I, II).

## product_attribute_value

| Kolumna | Typ | Reguły |
|---|---|---|
| id | bigint PK | sekwencja |
| product_id | bigint FK → product | ON DELETE CASCADE |
| attribute_id | bigint FK → attribute | |
| value_text | varchar(1000) | |
| value_num | numeric(19,4) | max 4 miejsca (R8) |
| value_bool | boolean | |
| dict_value_id | bigint FK → dictionary_value | |
| | | CHECK: dokładnie jedna z czterech kolumn NOT NULL |

Wielowartościowe = wiele wierszy. Jednowartościowe ≤ 1 wiersz i brak powtórzeń wartości — w domenie.
Zgodność typu kolumny z `attribute.type` i słownika z `attribute.dictionary_id` — w domenie.

## Indeksy

- `V1` (konieczne od początku): PK, UNIQUE (`product.ean`, `attribute.code`,
  `dictionary_value(dictionary_id, normalized_value)`, `category.path`), FK
  `product_attribute_value(product_id, attribute_id)` — odczyt wartości produktu.
- `V3` (po danych): `product_attribute_value(attribute_id, dict_value_id, product_id)
  WHERE dict_value_id IS NOT NULL` (częściowy — tylko wartości słownikowe) — filtr „wydawnictwo X”; `product(category_id)`. Indeksy pod listę (`pg_trgm`, sortowanie `(name, id)`,
  `(modified_at, id)`) — w specu 002, weryfikowane `EXPLAIN ANALYZE`.

## Reguły domenowe (jedno miejsce — konstytucja I)

- `isFilled(values)`: true, gdy istnieje wartość: bool (także false), liczba (także 0), tekst
  z niebiałym znakiem, pozycja słownika. Pusta lista / null / `""` / same spacje → false.
- `completeness(product, effectiveAttributes)` → `(filled, total)` po wymaganych atrybutach.
- `ProductInvariant.check(product)`: ACTIVE ⇒ filled = total; w przeciwnym razie błąd z listą
  brakujących atrybutów (kod atrybutu → powód).
- Walidacja wartości: typ, skala liczby ≤ 4, słownik atrybutu, atrybut należy do efektywnego
  zestawu kategorii, kategoria jest liściem, EAN-13 z cyfrą kontrolną, unikalność EAN.

## Przejścia statusu

`DRAFT → ACTIVE` tylko przy komplecie; `ACTIVE → DRAFT` zawsze dozwolone (jawna decyzja
użytkownika); zmiana wartości/kategorii produktu ACTIVE dozwolona tylko, jeśli wynik zachowuje
komplet. System nigdy sam nie zmienia statusu (decyzje 5 i 10).
