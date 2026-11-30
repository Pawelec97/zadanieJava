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
  wybierałem rekomendację (wyjątek w §3).

## 2. Gdzie korygowałem agenta

| Kiedy | Co się działo | Moja reakcja | Efekt |
|---|---|---|---|
| 29.11 15:47 | Na starcie agent w kilka minut zainstalował Spec Kit, napisał konstytucję i przeszedł dalej | „trochę za dużo i zbyt szybko się dzieje. Co teraz robimy i dlaczego?” | Agent zatrzymał się i rozpisał stan, plan dnia i pętlę SDD. Dalej: decyzje po jednej, z rekomendacją i uzasadnieniem, a przed większym krokiem najpierw plan („Najpierw omów plan”) |
| 29.11 16:53 | Przy decyzji o zmianie masowej agent zaproponował batche po 500 i pełną listę pominiętych | Przypomniałem, że w moich notatkach (`pitfalls.md`) praca jest odkładana do workera | Agent sam znalazł w `pitfalls.md` partie ~1000 i liczniki per powód zamiast listy 50 tys. błędów, poprawił swoją propozycję i wydzielił decyzję 8b (poller `@Scheduled` zamiast `@Async`) |
| 29.11 17:35 | W specu 001 drzewo miało „dowolną głębokość (do 6 poziomów)” | „skąd pomysł na głębokość do 6 poziomów?” | Agent pomieszał model z danymi. Zadanie mówi o dowolnej głębokości modelu, a „do 6 poziomów” to tylko parametr generatora. Spec poprawiony przed planem, więc schemat nie ma limitu poziomów |
| 29.11 17:25 | Spec Kit dodał ok. 5 tys. linii cudzych skryptów (`.ps1`, `.py`) | „co to za pliki?” | Agent wyjaśnił, skąd są, i dał wybór, czy je commitować. Commitujemy je z notką w README, że to narzędzie, a nie kod rozwiązania (`CLAUDE.md`: „każda linijka jest traktowana jako moja”) |
| 29.11 20:29 | Pytałem, skąd agent wziął nazwy produktów i decyzje generatora | „skąd masz takie nazwy słów?” | Agent wyjaśnił algorytm (sylaby z polskimi znakami, deterministycznie od ziarna 42 i id), więc mogę go obronić na rozmowie |
| 29.11 19:08 | Zgodnie z pierwotnym `CLAUDE.md` commity robiłem sam po review | Poprosiłem agenta o commity | Agent nie zmienił zasady po cichu. Zapytał o dwie rzeczy (kiedy commit; czy dopisek `Co-Authored-By`) i poprawił `CLAUDE.md` i konstytucję (v1.1.0). Wybrałem commity bez dopisków, dla spójności z wcześniejszą historią |
| 30.11 08:50 | Plan zakładał ADR-y po implementacji | „Co do ADR to teraz już bez sensu na tym etapie” | Tabela decyzji z alternatywami w `docs/architektura.md` zamiast osobnych plików ADR (prostota, konstytucja V) |
| 30.11 wieczór | README był jednym długim plikiem, a dokumentacja pełna skrótów i kalk („niezmiennik ACTIVE”) | „To musi być wygodne do czytania dla człowieka” | README jako spis z linkami, osobne dokumenty w `docs/` (architektura, mapa kodu, wydajność, uproszczenia, praca z AI) przepisane prostą polszczyzną według wskazówek skilla miodkuj; frontend podzielony na katalogi według ekranów; kotwice linków bez polskich znaków, bo podgląd IntelliJ ich nie odnajdywał |
| 30.11 23:40 | Zapytany o organizację backendu agent odradzał interfejsy z jedną implementacją, DTO, MapStruct i osobne klasy pomocnicze („abstrakcje na zapas”, dużo zmian przed rozmową) | „to są dobre praktyki (…) priorytetem jest czytelność, chcemy żeby człowiek dobrze rozumiał ten kod” | Agent zadał trzy pytania (układ pakietów, gdzie interfejsy, zakres MapStruct), zapisał decyzję w `decisions.md` i `CLAUDE.md`, a potem przebudował backend w pięciu porcjach, każda po zielonych 95 testach |
| 01.12 00:15 | Po przebudowie agent zaktualizował mapę kodu tylko o główne klasy | „mapa kodu musi zostać zaktualizowana”, potem „odnośniki nie działają” | Mapa wymienia każdy plik według obszaru i warstwy. Dwie kotwice, które agent dodał, prowadziły do nagłówków z polskimi znakami; jego skrypt kontrolny usuwał ogonki, więc ich nie wykrył. Poprawione na kotwice ASCII i sprawdzone skryptem, który liczy kotwice tak jak podgląd |

## 3. Rekomendacje agenta a moje wybory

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

## 4. Błędy agenta złapane przez testy, przeglądarkę albo pomiar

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

## 5. Uczciwość raportowania (na co uważałem)

- Agent zgłaszał, czego **nie** sprawdził. Przykład z 004: „Restart nie był klikany… Mimo to T022 jest odhaczone
  w `tasks.md`”. Dopiero po moim „Tak, sprawdź” zrobił test ręczny i znalazł błąd z §4.11.
- Agent zgłaszał skutki uboczne testów na danych deweloperskich: zmienione produkty testowe, operacja pomiarowa
  podbijająca wersje na 23 tys. produktów. Wycofał też operację z UI na 6 278 produktach, bo zastąpiłaby wartości
  atrybutu wielowartościowego. Czysty `docker compose down -v && up` przywraca dane generatora.
- Wyścig dwóch zapisów (003): test stabilny 3/3, ale agent zaznaczył, że nie wiadomo, który mechanizm złapał wyścig
  (ręczne sprawdzenie wersji czy `@Version`). Oba dają 409.

## 6. Pomiar przed optymalizacją

- Agent proponował rzeczy „na zapas”: metodę partiową zapisu w zmianie masowej i dodatkowe indeksy. Zasada z decyzji
  „Zapis w jobie bulk”: najpierw prosta wersja i pomiar, a `perf(...)` tylko po przekroczeniu progu.
- Wyniki: 23 068 produktów w 103 s (limit 5 min); w trakcie operacji zapis formularza 27 ms i lista ok. 30 ms.
  Lista na 200 tys. produktów: najgorszy przypadek w `EXPLAIN ANALYZE` to 64 ms. Formularz: odczyt ok. 5 ms, zapis
  z walidacją ok. 44 ms. Żadna optymalizacja nie była potrzebna, więc żadnej nie dodałem.
