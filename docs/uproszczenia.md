# Uproszczenia i co dalej

[← README](../README.md)

Świadome uproszczenia przy budżecie jednego dnia pracy i to, co zrobiłbym dalej.

## Infrastruktura, której świadomie nie ma
Nie dodałem jej, bo przy tej skali kosztuje więcej, niż daje. Wprowadziłbym ją, gdy:
- **Elasticsearch / OpenSearch** — wyszukiwanie pełnotekstowe z polską odmianą, literówkami, synonimami, facetami
  z licznikami, miliony produktów. Jako read model zasilany zdarzeniami / CDC; Postgres zostaje źródłem prawdy.
- **Kafka** — gdy inne systemy (sklep, wyszukiwarka, marketplace’y) potrzebują zdarzeń `ProductActivated` /
  `ProductChanged` — z transactional outbox. Nie jako kolejka zmiany masowej: tabela daje status i raport.
- **Redis** — cache drzewa kategorii i definicji atrybutów przy wielu instancjach (przy jednej — Caffeine).

## Model i edycja definicji
- **Brak edycji drzewa kategorii i definicji atrybutów** — powstają w generatorze. Przy edycji: atrybut można
  oznaczyć jako wymagany dopiero, gdy nie ma ACTIVE bez wartości (ścieżka: opcjonalny → zmiana masowa → wymagany);
  przeniesienie poddrzewa = przepisanie `path` i przeliczenie kompletności produktów w poddrzewie.
- **Redefinicja atrybutu na dziecku może tylko zaostrzać** (opcjonalny → wymagany) — pilnowane w generatorze
  i testem na całej bazie, nie w API.
- **Tylko EAN-13** — EAN-8 / GTIN-14 to ten sam algorytm cyfry kontrolnej, inne długości.
- **Generator jako migracja** wykonuje się raz — po zmianie jego logiki trzeba `down -v`.

## Lista
- **Sortowanie po nazwie w kolacji bazy** (`en_US.utf8`), nie wg polskiej normy — dalej kolacja ICU `pl-x-icu`
  w indeksie i `ORDER BY`.
- **Dokładny licznik i OFFSET** — przy milionach produktów: licznik szacowany („ponad 10 000”) i keyset
  pagination po `(sort, id)`.
- **Jedna para (atrybut, wartość) w filtrze słownikowym** — kilka par to kolejne `EXISTS` na tym samym indeksie.
- **`pg_trgm` bez odmiany słów i literówek** — patrz Elasticsearch.
- **Filtr kategorii jako wyszukiwalna lista pełnych ścieżek** (~500) zamiast drzewa.
- **Link do widoku to filtr, nie migawka** — kolega zobaczy aktualne wyniki, nie te z chwili wysłania.

## Formularz
- **Konflikt bez podglądu różnic i scalania** — dane użytkownika zostają, ale scalenie jest ręczne. Dalej: podgląd
  „Twoje / aktualne” per pole albo automatyczne scalanie zmian w różnych polach.
- **Brak historii zmian, usuwania produktów i informacji „kto zmienił”** (brak logowania). Historia jako tabela
  audytu w tej samej transakcji co zapis.
- **Nieużywane wartości słownika zostają** (np. dodane z porzuconego formularza) — sprzątanie okresowe albo moderacja.
- **Id z przerwami** — Hibernate rezerwuje pulę 50 id na start (`allocationSize`); cecha optymalizacji, nie błąd.

## Zmiana masowa
- **Kolejka w tabeli, jeden worker.** `SKIP LOCKED` już teraz nie pozwala dwóm instancjom podjąć tej samej operacji,
  ale przy wielu instancjach restart jednej oznaczałby jako przerwane operacje innych — wtedy dzierżawa
  (`locked_by`, `heartbeat_at`) zamiast „`RUNNING` po starcie = przerwana”.
- **Przerwana operacja nie jest wznawiana** (snapshot i wyniki zostają, więc wznowienie to powrót pozycji
  `result IS NULL` do kolejki) **ani cofana** (wymagałoby zapisu poprzednich wartości).
- **Twarde zabicie procesu** (`kill -9`, awaria) może zostawić do 499 produktów zmienionych bez wyniku w raporcie —
  wyniki zapisywane są partiami po 500. Pełna zgodność: wynik w tej samej transakcji co produkt (+1 zapytanie na
  produkt). Zwykłe zatrzymanie (`docker compose stop`/`restart`) zapisuje wyniki — sprawdzone.
- **Tylko „zastąp”** dla wielowartościowych — „dodaj do istniejących” / „usuń wartość” to dalszy krok.
- **Raport: liczniki per powód i 5 przykładów** — pełna lista jest w `bulk_job_item` (eksport CSV — dalszy krok);
  brak sprzątania starych operacji.
- **Ręczne zaznaczenie żyje w stanie strony** — przeładowanie je czyści (filtry zostają w adresie).

## Inne
- Front nie odróżnia „ładowanie danych” od „backend nie działa” (oba to 502/504 z nginx) — produkcyjnie osobny
  status ładowania / readiness probe.
- Liczby przesyłane jako tekst dziesiętny (bez utraty precyzji `numeric(19,4)` w JS).
- Brak strojenia PostgreSQL w kontenerze (`shared_buffers`, `work_mem`) — domyślne ustawienia wystarczyły.
