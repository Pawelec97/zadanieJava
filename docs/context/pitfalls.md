# Pułapki

Materiał roboczy spisany przed implementacją: na co uważać. Wszystkie punkty z sekcji A i B zostały
zrealizowane; tam, gdzie wykonanie różni się od pierwotnej notatki, dopisałem „**Stan:**”. Punkty z sekcji C
są opisane w [`docs/uproszczenia.md`](../uproszczenia.md).

## A. Rdzeń — budować porządnie (w kolejności ważności)
1. **Wartości atrybutów omijają `@Version`.** Są w osobnej tabeli, więc zmiana samych wartości nie podbija
   wersji produktu. Każdy zapis wartości aktualizuje wiersz `product` (version, modified_at, kompletność).
2. **Reguła ACTIVE w jednym miejscu.** Formularz, zmiana kategorii i bulk → ta sama walidacja, ta sama
   transakcja co zapis (inaczej wyścig: A aktywuje na starym odczycie, B czyści wymagane pole).
   Jedna funkcja `isFilled`: `false`/`0` uzupełnione; `""`, spacje, pusta lista — nie. Uwaga na `!value` w JS.
3. **Zmiana masowa jako job w bazie.** Snapshot listy ID przy tworzeniu (filtr to ruchomy cel), batche ~1000
   w osobnych transakcjach, wynik per produkt z powodem, podbijanie `version` (inaczej formularz nadpisze bulk),
   liczniki per powód zamiast listy 50k błędów. Status joba przetrwa odświeżenie strony.
   **Stan:** każdy produkt we własnej transakcji przez `ProductService.save`; wyniki i liczniki zapisywane
   partiami po 500.
4. **Kompletność liczona przy zapisie** (`required_filled`/`required_total`), nie przy odczycie listy.
5. **Indeksy pod realne zapytania listy.** `pg_trgm` (nie działa dla 1–2 znaków → minimalna długość frazy),
   materialized path, indeks EAV, `ORDER BY name, id`. `EXPLAIN ANALYZE` dla popularnego i rzadkiego
   wydawnictwa oraz kategorii głównej. `ANALYZE` po imporcie. Brak N+1 (ścieżka kategorii zdenormalizowana).
6. **Unikalność słownika po normalizacji** (trim, zwinięte spacje, lower, NFC) + `INSERT … ON CONFLICT DO NOTHING`
   i `SELECT` przy dodawaniu z formularza (dwie osoby dodają to samo naraz).
7. **Generator szybki i spójny.** `COPY` lub JDBC batch z `reWriteBatchedInserts=true`, sekwencje zamiast `IDENTITY`.
   Rozkład nierówny (Zipf dla wydawnictw, nierówne drzewo, produkty głównie w liściach, część niekompletnych).
   Produkty ACTIVE spełniają regułę + test niezmiennika na całej bazie. Idempotentny (nie generuje przy każdym starcie).
   **Stan:** `COPY FROM STDIN`, migracja Flyway `V2` (wykonuje się raz), sekwencje + `setval`.

## B. Drobne, ale tanie — zrobić przy okazji
- EAN jako `varchar` + cyfra kontrolna (zera wiodące).
- Autocomplete słownika: debounce, anulowanie starych zapytań, limit; API produktu zwraca etykiety wybranych wartości.
- Zmiana kategorii w formularzu: stare pola nie mogą lecieć w payloadzie (RHF `shouldUnregister` / jawne czyszczenie);
  backend i tak odrzuca nadmiarowe atrybuty.
- Wersja produktu pobrana przy otwarciu formularza jedzie w żądaniu zapisu. Nie używać daty jako tokenu
  (Postgres µs vs JS ms).
- 409: przynajmniej komunikat i przeładowanie, najlepiej bez utraty wpisanych danych.
- URL: debounce + `replace` przy wpisywaniu; nieprawidłowe parametry (usunięta kategoria, strona poza zakresem) → łagodny fallback.
- Compose: `healthcheck` + `depends_on: condition: service_healthy`.
- Atrybut liczbowy: jasny typ, parsowanie przecinka („12,5”).

## C. Tylko opisać w README (nie budować)
- Wznawianie jobów po restarcie, wiele instancji (`FOR UPDATE SKIP LOCKED`), klucz idempotencji.
  Na teraz: jeden worker, joby RUNNING przy starcie oznaczane jako przerwane.
- Kaskada po zmianie definicji kategorii (nowy wymagany atrybut, przeniesienie w drzewie) i przeliczenie kompletności.
- Konflikt atrybutu zdefiniowanego na rodzicu i dziecku.
- Kolacja ICU `pl-PL` do sortowania (Ł za Z w kolacji `C`), keyset pagination, przybliżony `COUNT`, dryf stron w trakcie bulka.
  **Stan:** nazwy sortowane w kolacji bazy `en_US.utf8`; kolacja `C` jest tylko na `category.path`.
- Diff przy konflikcie edycji, tryb „dodaj/zastąp” w bulku, raport błędów do pobrania.
- Precyzja `BigDecimal` w JSON/JS.
- Strojenie Postgresa w kontenerze (`shared_buffers`, `work_mem`).
- Link do widoku to filtr, nie migawka — kolega może zobaczyć inne wyniki.

## Sygnały over-engineeringu
- Nowy komponent infrastruktury (Kafka, Redis, ES).
- Abstrakcje „na przyszłość”: generyczny silnik reguł, porty i adaptery do wszystkiego, wiele modułów Maven.
- Dopieszczanie UI ponad czytelną tabelę i formularz z gotowej biblioteki.
- Testy getterów zamiast reguły ACTIVE, konfliktu wersji i bulka.
