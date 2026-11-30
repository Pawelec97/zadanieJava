# Praca z AI: przykłady z sesji (materiał do docs/praca-z-ai.md)

Źródło: zapisy dwóch sesji Claude Code w tym projekcie (29.11 15:39 – 30.11 08:57) i historia commitów.
Godziny lokalne.

## 1. Przebieg w liczbach

- Cztery części (`specs/001`–`004`), każda przez pętlę Spec Kit: `specify` → `clarify` → `plan` → `tasks` →
  implementacja porcjami. 57 commitów do końca implementacji, każda porcja kończy się zielonymi testami.
- Moich decyzji było ok. 35:
  - 11 decyzji modelu i zasad z `decisions.md` (+ 8b);
  - 4–5 odpowiedzi `clarify` w każdym specu;
  - decyzje planu (D1/D2) w 002, 003 i 004;
  - kilka decyzji procesu: usunięcie `shop/`, pakiet `com.pawelec97.catalog`, Mantine, commity.

  Agent przy każdej decyzji pokazywał 2–3 warianty z konsekwencjami i rekomendacją. Prawie zawsze
  wybierałem rekomendację (wyjątki w §2).

## 2. Rekomendacje agenta a moje wybory

- **Wybory wbrew rekomendacji:**
  - commity bez dopisku AI. Agent proponował `Co-Authored-By`. Wybrałem brak dopisku, bo wcześniejsze commity
    go nie miały, a pracę z AI opisuję jawnie w README;
  - warstwy w backendzie (30.11). Agent radził zostać przy płaskich pakietach według funkcji, bez interfejsów,
    DTO i MapStruct. Wybrałem układ funkcja + warstwy z interfejsami serwisów i repozytoriów, DTO i MapStruct,
    bo priorytetem jest czytelność kodu dla osoby, która go przegląda.
- Pozostałe rekomendacje przyjąłem. Dlatego na rozmowie muszę umieć uzasadnić każdą z nich sam. Uzasadnienia
  i odrzucone alternatywy są w `decisions.md`, w Clarifications specyfikacji i w `research.md`. Przykłady
  z clarify:
  - atrybut można zaostrzać w poddrzewie (wymagany niżej, nigdy odwrotnie);
  - EAN da się szukać po prefiksie od 7 cyfr;
  - wersja przy zapisie to pole `version` w treści `PUT`, nie `ETag`.

## 3. Błędy agenta złapane przez testy, przeglądarkę albo pomiar

Każdy z nich naprawiony przed commitem porcji, poza 11., który poszedł osobnym `fix(bulk)`.

1. **Kompilacja generatora** (001): sterownik PostgreSQL miał w `pom.xml` zasięg `runtime`, a `COPY` potrzebuje
   jego API przy kompilacji. Złapane przez build.
2. **Duplikat klucza w generatorze** (001): generator „zaostrzał” (oznaczał jako wymagany) atrybut, który przed
   chwilą sam dodał do tej kategorii. Wynik: `duplicate key category_attribute_pkey`. Flyway wycofał migrację,
   a poprawka zaostrza tylko atrybuty dziedziczone. Złapane przez test niezmienników na wygenerowanych danych.
3. **Za wczesny pomiar** (001): sprawdzenie idempotencji startu trafiło w restartujący kontener (502). Agent sam to
   wychwycił i powtórzył pomiar po gotowości backendu.
4. **Stary obraz w kontenerze** (002, 003): nieudany build frontu (błąd typów resolvera) albo nieprzebudowany backend
   zostawiał w dockerze starą wersję, a w przeglądarce był 404 na nowym endpoincie. Od tego czasu redeploy zawsze
   z `--force-recreate`, a po buildzie sprawdzenie, czy faktycznie się udał.
5. **Formularz po zapisie** (003): po udanym zapisie formularz dalej był „zmieniony”. Diagnoza w przeglądarce na
   najprostszym przypadku (zmiana samej nazwy): reset nie wypełniał pustych list dla znanych pól.
6. **Zmiana kategorii tam i z powrotem** (003): formularz był „zmieniony”, choć wartości wróciły do stanu
   początkowego. Poprawka to porównanie treści (`hasChanges`) zamiast flagi `dirty`. Dopisany test Vitest.
7. **Walidacja zod** (003): „expected array, received undefined” dla pól, których nie było w danych.
8. **404 ponawiane przez 3 s** (003): globalna reguła ponawiania w TanStack Query obejmowała też 4xx. Teraz 4xx
   nie jest ponawiane, a „backend startuje” jest ponawiane do skutku.
9. **Filtr słownikowy** (002): ponowne wybranie zaznaczonej wartości odznaczało ją i czyściło filtr.
10. **Kodowanie plików** (004): pomocniczy skrypt Pythona zapisał pliki w cp1250 z CRLF. Agent to zauważył, cofnął
    zmiany i zrobił je ponownie narzędziem edycji.
11. **Raport po restarcie** (004), **jedyny błąd, którego nie złapały testy automatyczne.** `BulkJobIT` sprawdzał
    tylko oznaczenie operacji jako „przerwana”. Ręczny `docker compose restart backend` w trakcie operacji na
    23 068 produktach pokazał 279 produktów zapisanych, ale w raporcie nieprzetworzonych. Przyczyna: wyniki są
    zapisywane raz na partię 500, a zatrzymanie przerywało partię w połowie. Poprawka w osobnym commicie
    `fix(bulk): save partial batch results on shutdown`: worker kończy bieżący produkt i zapisuje wyniki części
    partii, a `ENTRYPOINT` w formie exec przekazuje Javie SIGTERM. Ryzyko przy twardym zabiciu procesu opisane
    w `docs/uproszczenia.md`.
12. **Stare klasy po przenosinach** (podział na warstwy): `mvn test` bez `clean` zostawił w `target/` klasę
    `ApiExceptionHandler` ze starego pakietu i kontekst Springa nie wstał (dwa beany o tej samej nazwie).
    Od tego czasu testy po przenosinach zawsze z `clean`.
13. **Dokumentacja po przebudowie** (podział na warstwy): mapa kodu opisywała tylko główne klasy, a dwie nowe
    kotwice wskazywały nagłówki z polskimi znakami (skrypt kontrolny porównywał je po usunięciu ogonków).
    Mapa wymienia teraz każdy plik według obszaru i warstwy, kotwice poprawione na nagłówki ASCII.

## 4. Uczciwość raportowania (na co uważałem)

- Agent zgłaszał, czego **nie** sprawdził. Przykład z 004: zadanie T022 (restart w trakcie operacji) było
  odhaczone w `tasks.md`, choć restartu nie wykonano ręcznie. Test ręczny wykonany na moją prośbę ujawnił
  błąd z §3.11.
- Agent zgłaszał skutki uboczne testów na danych deweloperskich: zmienione produkty testowe, operacja pomiarowa
  podbijająca wersje na 23 tys. produktów. Wycofał też operację z UI na 6 278 produktach, bo zastąpiłaby wartości
  atrybutu wielowartościowego. Czysty `docker compose down -v && up` przywraca dane generatora.
- Wyścig dwóch zapisów (003): test stabilny 3/3, ale agent zaznaczył, że nie wiadomo, który mechanizm złapał wyścig
  (ręczne sprawdzenie wersji czy `@Version`). Oba dają 409.

## 5. Pomiar przed optymalizacją

- Agent proponował rzeczy „na zapas”: metodę partiową zapisu w zmianie masowej i dodatkowe indeksy. Zasada z decyzji
  „Zapis w jobie bulk”: najpierw prosta wersja i pomiar, a `perf(...)` tylko po przekroczeniu progu.
- Wyniki: 23 068 produktów w 103 s (limit 5 min); w trakcie operacji zapis formularza 27 ms i lista ok. 30 ms.
  Lista na 200 tys. produktów: najgorszy przypadek w `EXPLAIN ANALYZE` to 64 ms. Formularz: odczyt ok. 5 ms, zapis
  z walidacją ok. 44 ms. Żadna optymalizacja nie była potrzebna, więc żadnej nie dodałem.
