# Quickstart: weryfikacja 002

## Wymagania

Pełne dane ze specu 001 (`docker compose up`, WSL); testy: `cd /mnt/d/zadanieJava/backend && ./mvnw test`
oraz `cd frontend && npm test`.

## 1. Lista w przeglądarce (US1, US5)

`http://localhost:3000` → tabela z 6 kolumnami, łączna liczba 200 000, strony z numerami; zmiana
sortowania (nazwa / data, oba kierunki) zmienia kolejność.

## 2. Filtry (US2–US4)

- fraza „ara” (fragment w środku słowa), EAN pełny z bazy, prefiks 7 cyfr;
- największa kategoria główna (≈ 69 884) i jej liść; + status DRAFT;
- atrybut słownikowy „Producent” → wpisać 2–3 litery → wybrać wartość; kombinacja z kategorią.

## 3. Link (US6, SC-005)

Ustawić wszystkie filtry, sortowanie i stronę 2 → odświeżyć (F5) → ten sam widok; skopiować adres
do nowej karty → ten sam widok; zmienić w adresie `categoryId=999999` i `page=99999` → lista bez
błędu, informacja o pominiętym parametrze, ostatnia strona.

## 4. Wydajność (SC-001–SC-003, SC-006)

Dla przypadków z research R8 `EXPLAIN (ANALYZE, BUFFERS)` zapytania strony i licznika
(`docker compose exec db psql -U catalog -d catalog`); czasy i kształt planu do
`docs/context/readme-notes.md`. Progi: strona 1 + licznik ≤ 1 s, strona 100 ≤ 2 s,
podpowiedzi ≤ 300 ms.

## 5. Testy

`ProductListQueryIT` (filtry, poddrzewo, EAN, słownik bez duplikatów wierszy, stabilna kolejność,
strony bez powtórzeń, licznik) i test Vitest parametrów URL.
