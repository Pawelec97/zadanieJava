# Research: 002 — lista produktów

Źródła: `docs/context/decisions.md` (✅), `docs/context/pitfalls.md`, konstytucja v1.1.0, `spec.md`
(z Clarifications), model ze specu 001. Decyzje spoza decisions.md (D1–D2) przyjęte 2026-11-29; wcześniej wymagały akceptacji przed
`/speckit-tasks`.

Kształt danych zmierzony na pełnym zbiorze (ziarno 42): największa kategoria główna — 69 884
produktów (35%); najpopularniejsza wartość słownika — 23 068 produktów; 67 107 par (atrybut,
wartość) ma dokładnie 1 produkt; największy słownik — 25 000 wartości; kolacja bazy `en_US.utf8`.

---

## R1. Budowa zapytania listy

- **✅ Przyjęte przez Pawła: JdbcTemplate** (decisions.md: „jOOQ albo JdbcTemplate”):
  - **Rekomendacja: `NamedParameterJdbcTemplate` + ręcznie składany SQL** — jedno zapytanie, pięć
    opcjonalnych warunków, dwa sortowania z białej listy; SQL widoczny 1:1 w kodzie i w `EXPLAIN`,
    zero konfiguracji.
  - Alternatywa: jOOQ — typowany DSL i ochrona przed literówkami w kolumnach, ale generowanie kodu
    ze schematu (plugin Maven + baza w buildzie) to ~1 h konfiguracji przy jednym zapytaniu.
  - Wspólne: parametry zawsze bindowane; nazwy kolumn sortowania tylko z enuma (brak SQL injection).
- Odrzucone: JPA Specifications / Criteria (decisions.md) — trudno kontrolować kształt SQL i JOIN-y.

## R2. Wyszukiwanie po nazwie (Clarifications Q1)

- **Decision**: `p.name ILIKE '%' || :q || '%'` + indeks GIN `pg_trgm` (`gin_trgm_ops`) na
  `product.name`; minimum 3 znaki (trigram), escapowanie `%`, `_`, `\` we frazie.
- **Rationale**: fragment w dowolnym miejscu, bez względu na wielkość liter; pg_trgm obsługuje `ILIKE`
  bez osobnej kolumny `lower(name)`. (decisions.md ✅, pitfalls A.5)
- **Alternatives**: `to_tsvector` (słowa, nie fragmenty), Elasticsearch (poza zakresem, README).

## R3. EAN — pełny i prefiks (Clarifications Q2)

- **Decision**: 13 cyfr → `p.ean = :ean`; 7–12 cyfr → zakres `p.ean >= :prefix AND p.ean < :prefixNext`
  (np. `'5901234'`…`'5901235'`), obsługiwany przez istniejący indeks UNIQUE na `ean`.
- **Rationale**: przy kolacji `en_US.utf8` `LIKE 'x%'` nie użyje zwykłego B-tree; dla samych cyfr
  zakres jest równoważny prefiksowi i nie wymaga nowego indeksu. `prefixNext` = prefiks z ostatnią
  cyfrą +1 (z przeniesieniem; `'9999999'` → górna granica pominięta).

## R4. Kategoria z poddrzewem

- **Decision**: `p.category_id IN (SELECT id FROM category WHERE path LIKE :path || '%')` —
  `category.path` ma kolację `C` (001), więc podzapytanie idzie po indeksie UNIQUE; produkty po
  `ix_product_category`. Nieistniejąca kategoria → front pomija parametr (FR-014).

## R5. Filtr wartości słownikowej (Clarifications Q3)

- **Decision**: `EXISTS (SELECT 1 FROM product_attribute_value v WHERE v.product_id = p.id AND
  v.attribute_id = :attributeId AND v.dict_value_id = :valueId)` — indeks częściowy z 001
  `(attribute_id, dict_value_id, product_id)` daje listę produktów z samego indeksu (index-only scan).
- **Rationale**: `EXISTS` nie mnoży wierszy dla atrybutów wielowartościowych (w przeciwieństwie do
  JOIN) i planer może zamienić je na semi-join od strony wartości (rzadkie) albo od strony produktów
  (popularne).

## R6. Sortowanie, tiebreaker, paginacja

- **Decision**: `ORDER BY p.modified_at DESC, p.id DESC` (domyślne) lub `p.name ASC|DESC, p.id ASC|DESC`;
  `LIMIT :size OFFSET (:page-1)*:size` (decisions.md ✅ OFFSET); indeksy `(modified_at, id)`
  i `(name, id)` — skan w obu kierunkach.
- `id` zawsze jako tiebreaker (konstytucja III, FR-012) — kolejność całkowita.
- Kolacja sortowania nazwy: domyślna bazy (Clarifications Q5); ICU `pl` — README.

## R7. Licznik (Clarifications Q4)

- **Decision**: osobne `SELECT count(*)` z tym samym `WHERE` (bez `ORDER BY`/`LIMIT`).
- **Rationale**: czytelniejsze niż `count(*) OVER ()`, który i tak przechodzi cały wynik przy każdej
  stronie; dwa proste zapytania łatwiej zmierzyć osobno w `EXPLAIN ANALYZE`.
- Ryzyko do zmierzenia: szeroki filtr (69 884 produkty w kategorii głównej, 23 068 dla wartości).

## R8. Plan pomiarów (SC-001, SC-003, SC-006)

Siedem przypadków z SC-001 + strona 100, każdy `EXPLAIN (ANALYZE, BUFFERS)` dla strony i licznika:
brak filtrów; kategoria główna (największa); wartość najpopularniejsza; wartość z 1 produktem; fraza
nazwy (częsta i rzadka); EAN pełny i prefiks; kategoria + status + wartość. Wyniki → `readme-notes.md`.
Jeśli któryś przypadek przekroczy próg — dodatkowy indeks/zmiana zapytania jako osobny commit
`perf(list): …` z planem przed i po (workflow.md).

## R9. Podpowiedzi wartości słownika (FR-009, SC-002)

- **Decision**: `SELECT id, value FROM dictionary_value WHERE dictionary_id = :d AND normalized_value
  LIKE '%' || :q || '%' ORDER BY (normalized_value LIKE :q || '%') DESC, normalized_value LIMIT 20`;
  fraza normalizowana tym samym `DictionaryNormalizer`; min. 2 znaki.
- Indeks: na start bez nowego (≤ 25 000 wierszy w słowniku — skan rzędu milisekund); pomiar w R8,
  ewentualny GIN trigram na `normalized_value` jako `perf`.

## R10. API

- **Decision**: REST JSON pod `/api` (contracts/api.md): lista, kategorie (płaska lista z pełną
  ścieżką), atrybuty słownikowe, podpowiedzi wartości. Walidacja parametrów na backendzie →
  `400` `ProblemDetail` z błędami per parametr (konstytucja II); łagodny fallback (FR-014) robi front,
  który zna listę kategorii i atrybutów i czyści nieznane parametry przed wywołaniem.
- Strona poza zakresem: backend zwraca pustą stronę z `total`; front przechodzi na ostatnią stronę.

## R11. Frontend

- Mantine (decisions.md ✅ — Paweł wybrał Mantine), TanStack Query (cache i anulowanie starych zapytań),
  stan w URL (decisions.md ✅).
- **✅ Przyjęte przez Pawła — routing: react-router**:
  - **Rekomendacja: `react-router`** (`useSearchParams` do stanu listy) — spec 003 i tak potrzebuje
    tras `/products/new` i `/products/:id`.
  - Alternatywa: własny hook na `URLSearchParams` + `history.replaceState` — bez zależności, ale
    w 003 trzeba by dopisać routing ręcznie.
- Wpisywanie frazy: debounce ~300 ms i `replace` w historii (pitfalls B, FR-015); zmiana filtra →
  `push` i strona 1 (FR-016).
- Filtr kategorii: wyszukiwalny `Select` z pełnymi ścieżkami (~500 pozycji) zamiast drzewa — prościej,
  a wpisanie „krymi” od razu zawęża; drzewo — dalszy krok.

## R12. Testy (konstytucja IV)

- Backend, integracyjny `ProductListQueryIT` na własnych małych danych: poddrzewo kategorii, EAN pełny
  i prefiks, fraza (w tym `%` i `_` we frazie), filtr słownikowy z atrybutem wielowartościowym (brak
  duplikatów wierszy), łączenie filtrów, stabilna kolejność przy równych nazwach i przechodzenie stron
  bez powtórzeń (SC-004), licznik = liczba wierszy.
- Frontend, Vitest: parsowanie i serializacja parametrów URL z fallbackiem (FR-013/014, SC-005).
- Bez testów UI komponentów (niskie ryzyko, czas).
