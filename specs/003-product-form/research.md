# Research: 003 — formularz produktu

Źródła: `docs/context/decisions.md` (✅, w tym decyzje 4 i 5), `docs/context/pitfalls.md` (A.1–A.2, A.6, B),
konstytucja v1.1.0, `spec.md` (z Clarifications), kod z 001–002 (`ProductService`, `ProductValidator`,
`DictionaryService`, `EffectiveAttributesQuery`, `ApiExceptionHandler`). Decyzja spoza decisions.md (D1)
przyjęta 2026-11-29.

---

## R1. Zapis — jedna ścieżka (konstytucja I)

- **Decision**: `POST /api/products` (nowy) i `PUT /api/products/{id}` (edycja) wołają istniejący
  `ProductService.save(ProductCommand)` bez zmian logiki. Walidacja, kompletność, `modified_at` i wersja —
  w jednej transakcji (001). Kontroler tylko mapuje JSON ↔ `ProductCommand` i wynik ↔ odpowiedź.
- **Rationale**: ta sama metoda posłuży zmianie masowej (004); formularz nie dostaje własnych reguł.

## R2. Wersja i konflikt (FR-014/015, Clarifications Q1)

- Wersja odczytana przy otwarciu formularza jedzie w żądaniu zapisu (pitfalls B; nie data — µs vs ms).
- **✅ Przyjęte przez Pawła — gdzie wersja w żądaniu: pole `version`**:
  - **Rekomendacja: pole `version` w treści `PUT`** — widoczne w kontrakcie, w logach i w teście jednym
    rzutem oka; `ProductCommand` już je ma.
  - Alternatywa: nagłówki HTTP `ETag` / `If-Match` — „podręcznikowy” REST (412 Precondition Failed),
    ale dodatkowa obsługa nagłówków po obu stronach przy jednym zasobie.
- Konflikt → `409` `ProblemDetail` (`ApiExceptionHandler` mapuje `ObjectOptimisticLockingFailureException` —
  zarówno z porównania wersji w serwisie, jak i z `@Version` przy wyścigu dwóch zapisów).

## R3. Odczyt produktu do formularza

- **Decision**: `GET /api/products/{id}` → pola produktu, `version`, kategoria (id + ścieżka), wartości
  pogrupowane po atrybucie, dla słownikowych z etykietą (`value`). Dwa zapytania: produkt (JOIN kategoria)
  i wartości (JOIN `dictionary_value` po etykiety) — bez N+1, niezależnie od liczby atrybutów.
- `404` `ProblemDetail`, gdy produkt nie istnieje (edge case: zły adres).

## R4. Pola formularza = efektywne atrybuty kategorii

- **Decision**: `GET /api/categories/{id}/attributes` → `EffectiveAttributesQuery` (001) rozszerzone o nazwę
  atrybutu; kolejność: wymagane, potem opcjonalne, alfabetycznie (Assumptions). Jedno zapytanie po prefiksie
  ścieżki z `bool_or` (zaostrzanie z 001).
- Front pobiera definicje dla bieżącej kategorii; po zmianie kategorii — dla nowej (cache TanStack Query).

## R5. Zmiana kategorii — podgląd i usuwanie (decyzje 4 i 5, FR-011–013)

- **Decision**: podgląd liczy front: wartości atrybutów, których nie ma w definicjach nowej kategorii →
  lista „Zostaną usunięte: atrybut = wartości”. Wartości w stanie formularza **nie są kasowane** do zapisu
  (powrót do poprzedniej kategorii je przywraca); przy zapisie front wysyła wyłącznie atrybuty nowej
  kategorii (pitfalls B: stare pola nie lecą w payloadzie).
- Backend: `ProductService` zastępuje wszystkie wartości wysłanymi i odrzuca atrybuty spoza kategorii
  (`ATTRIBUTE_NOT_IN_CATEGORY`) — druga linia obrony. ACTIVE bez kompletu nowej kategorii → `400` z błędami
  pól (decyzja 5, istniejący `ProductValidator`).

## R6. Słownik z formularza (FR-016/017, Clarifications Q2)

- **Decision**: `POST /api/attributes/{id}/values` `{ "value": "…" }` → `DictionaryService.addValue` (001,
  `ON CONFLICT DO NOTHING` + `SELECT`) dla słownika atrybutu → `{id, value, created}`; `201` dla nowej,
  `200` dla istniejącej. Podpowiedzi — istniejące `GET /api/attributes/{id}/values` (002).
- Wartość dodawana od razu (Clarifications Q2) — niezależnie od zapisu produktu.

## R7. Liczby (FR-004, Clarifications Q4 z 001)

- **Decision**: w JSON liczby jako **tekst dziesiętny** (`"12.5"`), deserializowany do `BigDecimal` — bez
  utraty precyzji `number` w JS. Front: wpis z przecinkiem lub kropką → normalizacja do kropki; walidacja
  ≤ 4 miejsc po przecinku i ≤ 15 cyfr części całkowitej (jak `ProductValidator`).

## R8. Formularz na froncie (CLAUDE.md: React Hook Form + zod)

- **Decision**: React Hook Form + zod; schemat zod budowany dynamicznie z definicji atrybutów (typ,
  wielowartościowość, wymagalność przy ACTIVE). Stan wartości: `attributes: Record<attributeId, string[]>`
  (tekst / liczba jako tekst / `"true"|"false"` / id wartości słownika) — jedna struktura dla wszystkich typów
  i dla wielowartościowych; konwersja do JSON API przy zapisie.
- Kompletność na żywo (FR-006): `isFilled` w TS — ta sama reguła co `AttributeValueRules` (spacja
  nierozdzielająca też jest białym znakiem); test Vitest na te same przypadki co test Javy.
- Walidacja frontu (Clarifications Q3): format + wymagane przy ACTIVE blokują wysłanie; błędy backendu
  (`errors` z ProblemDetail: `name`, `ean`, `categoryId`, `attributes.<kod>`) mapowane na pola przez `setError`.
- Kategoria: ten sam wyszukiwalny `Select` co na liście, tylko liście (`leaf`).
- Słownik: `Select`/`MultiSelect` z wyszukiwaniem po API (jak filtr w 002) + opcja „Dodaj „…””.

## R9. Niezapisane zmiany (FR-010)

- **Decision**: `useBlocker` z react-router (wymaga routera danych → przejście z `BrowserRouter` na
  `createBrowserRouter`, bez zmian tras listy) + `beforeunload` dla zamknięcia karty.
- Alternatywa odrzucona: tylko `beforeunload` — nie łapie nawigacji wewnątrz aplikacji („wstecz” do listy).

## R10. Testy (konstytucja IV)

- Backend, `ProductApiIT` (MockMvc, Testcontainers): `409` przy nieaktualnej wersji z treścią ProblemDetail;
  `400` z błędami per pole (ACTIVE bez kompletu, zły EAN); zmiana kategorii: wartości spoza nowej kategorii
  znikają przy zapisie, ACTIVE bez kompletu nowej kategorii odrzucony, przełączenie na DRAFT przechodzi;
  odczyt produktu z etykietami słownika; dodanie wartości słownika (nowa / istniejąca).
- Front, Vitest: `isFilled`/kompletność, parsowanie liczby, budowa payloadu (pomija atrybuty spoza kategorii,
  puste wartości), lista „zostaną usunięte” przy zmianie kategorii.
