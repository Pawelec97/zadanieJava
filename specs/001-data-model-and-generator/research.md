# Research: 001 — model danych i generator

Źródła decyzji: `docs/context/decisions.md` (✅), `docs/context/pitfalls.md`, konstytucja v1.0.0,
`spec.md` (z Clarifications). Pozycje oznaczone **✅ Przyjęte przez Pawła** nie wynikały wprost z tych
dokumentów — przyjęte 2026-11-29 (D1–D5 w plan.md) i dopisane do `decisions.md`.

---

## R1. Przechowywanie wartości atrybutów

- **Decision**: EAV z typowanymi kolumnami (`value_text`, `value_num`, `value_bool`,
  `dict_value_id`), CHECK „dokładnie jedna kolumna niepusta”, FK do `dictionary_value`.
- **Rationale**: integralność referencyjna słownika, tani filtr „wartość słownika X” po indeksie,
  zmiana masowa jako operacje na wierszach. (decisions.md ✅)
- **Alternatives**: JSONB + GIN — traci FK, bulk przepisuje dokumenty.

## R2. Drzewo kategorii

- **Decision**: materialized path + zdenormalizowana ścieżka nazw (`full_name_path`) do wyświetlania.
- **Rationale**: filtr poddrzewa jednym predykatem po indeksie, dowolna głębokość bez zmian schematu,
  brak N+1 przy wyświetlaniu ścieżki. (decisions.md ✅)
- **Alternatives**: closure table (więcej wierszy, prostsze przenoszenie poddrzew — poza zakresem),
  rekurencyjne CTE (koszt przy każdym zapytaniu listy).
- **✅ Przyjęte przez Pawła — wariant ścieżki** (decisions.md podaje oba):
  - **Rekomendacja: tekst `'/1/5/23/'` + `LIKE '/1/5/%'`** z indeksem `text_pattern_ops`.
    Bez rozszerzenia, zrozumiałe na pierwszy rzut oka, wystarczające przy ~500 kategoriach.
  - Alternatywa: `ltree` + GiST — bogatsze operatory (`<@`), ale dodatkowe rozszerzenie i składnia
    do wytłumaczenia, bez realnego zysku przy tej skali.

## R3. Gdzie i jak uruchamia się generator

Wymagania: raz, automatycznie, przy pierwszym starcie (FR-019/020); gotowość dopiero po
załadowaniu (FR-020a); przerwane ładowanie nie może wyglądać na „dane istnieją” (Edge Cases).

- **✅ Przyjęte przez Pawła — mechanizm** (decisions/pitfalls dopuszczają „przy starcie, skrypt lub migracja”):
  - **Rekomendacja: Java migration Flyway (`V2__generate_data`) jako bean Springa.**
    - Idempotencja za darmo: Flyway zapisuje wykonanie w `flyway_schema_history` i nie uruchomi
      migracji drugi raz.
    - Gotowość za darmo: Spring nie wystartuje serwera HTTP, dopóki Flyway nie skończy → FR-020a.
    - Przerwanie bezpieczne: migracja w PostgreSQL działa w transakcji; przerwanie = rollback,
      a następny start ładuje od nowa automatycznie (lepiej niż założenie „wyczyść środowisko”
      w spec.md — do aktualizacji Assumptions).
    - Indeksy pomocnicze w osobnej migracji **po** danych (`V3`) → szybsze ładowanie.
    - Bean Springa → rozmiar danych z konfiguracji (`catalog.generator.*`); testy ładują mały zbiór.
  - Alternatywa: `ApplicationRunner` + tabela-znacznik „wygenerowano” — trzeba ręcznie obsłużyć
    gotowość (health DOWN do końca), idempotencję i stan po przerwaniu.
  - Alternatywa: osobny skrypt SQL / kontener jednorazowy — trudniej o realistyczny rozkład
    i spójność kompletności z regułą domenową.

## R4. Technika ładowania danych

- **✅ Przyjęte przez Pawła (rekomendacja)** (pitfalls.md: „`COPY` lub JDBC batch z `reWriteBatchedInserts=true`”):
  - **Rekomendacja: `COPY ... FROM STDIN`** przez `CopyManager` sterownika PostgreSQL, strumieniowo
    (bez trzymania 4 mln wierszy w pamięci). Najszybsza ścieżka do ~4 mln wierszy; oczekiwany czas
    całości rzędu 1–2 min, z zapasem do SC-001 (≤ 5 min).
  - Alternatywa: JDBC batch z `reWriteBatchedInserts=true` — prostszy kod, kilkukrotnie wolniejszy.
- ID nadawane przez generator z liczników w pamięci; po załadowaniu `setval` na sekwencjach
  (pitfalls: sekwencje zamiast `IDENTITY`). Hibernate korzysta z tych sekwencji (`allocationSize` 50).
- Na koniec `ANALYZE` (pitfalls A.7).

## R5. Spójność generatora z regułą ACTIVE

- **Decision**: generator nie przechodzi przez JPA ani serwis zapisu (wydajność), ale liczy
  kompletność i decyduje o statusie **tą samą czystą klasą domenową** (`isFilled` + kalkulator
  kompletności), której używa zapis produktu. Dodatkowo test integracyjny sprawdza niezmiennik
  zapytaniem SQL na całej bazie (SC-004).
- **Rationale**: zasada I wymaga jednej reguły; tu jest jedna reguła i dwa wywołania — zapis
  pojedynczy (transakcja JPA) i generator (transakcja migracji). Wpis w Complexity Tracking.
- **Alternatives**: generator przez serwis domenowy — 200 tys. zapisów przez JPA łamie zasadę III.

## R6. Rozkład danych (FR-021, SC-005, Clarifications Q5)

- **Decision**:
  - Drzewo: kilka korzeni (~8), nierówny branching, gałęzie o głębokości 2–6, ~500 węzłów, produkty
    tylko w liściach; liczba produktów na liść z rozkładu długiego ogona.
  - Atrybuty: ~300; ogólne na korzeniach, specyficzne niżej; ~10% przypisań zaostrza wymaganie
    w poddrzewie (Clarifications Q1); efektywny zestaw liścia ~15–30 atrybutów → średnio ~20 wartości.
  - Słowniki: kilka (np. wydawnictwa/producenci ~30 tys., kolory, kraje, języki…), łącznie ~50 tys.;
    popularność wartości z rozkładu Zipfa (top 1% ≥ 30% użyć).
  - Status: ~70% ACTIVE (komplet), ~30% DRAFT (≈80% niekompletnych, ≈20% kompletnych).
  - EAN-13 unikalne, z poprawną cyfrą kontrolną, część z zerem wiodącym.
- **✅ Przyjęte przez Pawła — stałe ziarno losowania**: rekomendacja tak (powtarzalny zbiór →
  powtarzalne `EXPLAIN ANALYZE` w README i stabilne testy).

## R7. Normalizacja słownika i równoczesne dodawanie

- **Decision**: normalizacja w Javie: NFC → trim → zwinięcie białych znaków → `toLowerCase(Locale.ROOT)`;
  diakrytyki zachowane. `UNIQUE (dictionary_id, normalized_value)`; dodawanie
  `INSERT … ON CONFLICT DO NOTHING` + `SELECT` istniejącej. (pitfalls A.6)
- **Alternatives**: kolumna generowana w bazie (`lower(normalize(...))`) — rozbija regułę na dwa
  języki; `SELECT` przed `INSERT` — wyścig przy równoczesnym dodaniu.

## R8. Liczby i EAN

- `value_num numeric(19,4)`; wartości z > 4 miejscami odrzucane w domenie (`BigDecimal.scale()`),
  nie zaokrąglane (Clarifications Q4).
- EAN: `varchar(13)` + CHECK `ean ~ '^[0-9]{13}$'`, cyfra kontrolna walidowana w domenie
  (konstytucja II). (Clarifications Q3)

## R9. Kompletność i wersja produktu

- **Decision**: `product.required_filled`, `product.required_total`, `product.version`,
  `product.modified_at` aktualizowane w tej samej transakcji przy każdej zmianie wartości lub
  kategorii (konstytucja I, FR-017/018). `@Version` na encji `Product`; zmiana samych wartości
  i tak podbija wersję, bo serwis zawsze modyfikuje wiersz `product`.

## R10. Uruchamianie testów z Testcontainers

- **✅ Przyjęte przez Pawła (rekomendacja)**: Docker jest w WSL, IntelliJ/Maven na Windows go nie widzi.
  - **✅ Przyjęte: testy uruchamiane w WSL** — JDK 21 w WSL (`openjdk-21-jdk-headless`) + Maven
    Wrapper (`backend/mvnw`) w repo; Testcontainers widzi lokalny socket Dockera bez konfiguracji.
    IntelliJ na Windows do pisania kodu i testów jednostkowych.
  - Alternatywa: wystawić daemon WSL na `tcp://localhost:2375` i ustawić `DOCKER_HOST` w Windows —
    testy z IntelliJ, ale niezabezpieczony port i konfiguracja do opisania.
  - Alternatywa: testy w kontenerze Maven z zamontowanym socketem.

## R11. Struktura kodu

- **Decision**: pakiety per obszar domeny w `com.pawelec97.catalog`: `category`, `attribute`,
  `dictionary`, `product`, `generator`. Bez osobnych warstw/modułów (konstytucja V). W każdym
  pakiecie tylko to, co potrzebne: encja, repozytorium, klasa reguł/serwis.
