# Praca z AI

[← README](../README.md)

**Narzędzia:** Claude Code (agent w repozytorium) i GitHub Spec Kit 1.4.6 (Spec-Driven Development).

**Proces** — dla każdej z czterech części (`specs/001`–`004`):
1. `specify` — CO i DLACZEGO, bez technologii (na podstawie treści zadania);
2. `clarify` — pytania agenta o niejasności, **odpowiedzi moje** (zapisane w sekcji Clarifications każdej specyfikacji);
3. `plan` — kluczowe decyzje architektoniczne podejmowałem ja (tabela w [`decisions.md`](context/decisions.md)), agent je
   rozpisywał w `research.md`, `data-model.md` i kontraktach API;
4. `tasks` → implementacja małymi porcjami: każda porcja kończy się zielonymi testami i commitem, review robiłem na
   historii, a uwagi szły kolejnym commitem `fix(...)` (stąd niespłaszczona historia).

Ramą była **konstytucja projektu** (`.specify/memory/constitution.md`): niezmiennik ACTIVE w jednym miejscu,
backend źródłem prawdy walidacji, pomiary na pełnych danych, testy tam, gdzie ryzyko, prostota ponad abstrakcje.
Agent miał też w `CLAUDE.md` twarde zasady (m.in. zakaz `saveAll` przy dużych wolumenach, N+1, `isFilled`
z `!value`, abstrakcji „na przyszłość”).

**Gdzie się sprawdziło:**
- szybkie rozpisanie wariantów decyzji z konsekwencjami;
- kod powtarzalny: mapowania, kontrolery, formularze;
- testy integracyjne z przygotowaniem danych;
- pomiary `EXPLAIN ANALYZE`;
- weryfikacja w przeglądarce według `quickstart.md` każdej części.

**Decyzje.** Agent przy każdej decyzji pokazywał 2–3 warianty z konsekwencjami i rekomendacją, po jednej decyzji
naraz. Wybór był mój (ok. 35 decyzji: `decisions.md`, Clarifications specyfikacji, decyzje planu). Rekomendację
odrzuciłem tylko raz, przy dopisku `Co-Authored-By` w commitach. Pozostałe przyjąłem świadomie, a ich uzasadnienia
i odrzucone alternatywy są zapisane w repozytorium.

**Gdzie korygowałem agenta (przykłady):**
- **Tempo.** Na starcie agent w kilka minut zainstalował Spec Kit i napisał konstytucję. Zatrzymałem go pytaniem
  „co teraz robimy i dlaczego?”. Od tej chwili: najpierw plan, potem decyzje po jednej, dopiero potem kod.
- **Model a dane.** W specyfikacji 001 drzewo miało „dowolną głębokość (do 6 poziomów)”. Na pytanie „skąd 6
  poziomów?” wyszło, że agent pomylił parametr generatora (dane z zadania) z ograniczeniem modelu. Poprawione przed
  planem, więc schemat nie ma limitu głębokości.
- **Zmiana masowa.** Agent proponował partie po 500 i pełną listę pominiętych produktów. Przypomniałem moje
  wcześniejsze notatki ([`pitfalls.md`](context/pitfalls.md)): job w tabeli, liczniki per powód zamiast listy dziesiątek tysięcy błędów.
  Z tego wyszła osobna decyzja: poller `@Scheduled` zamiast `@Async`.
- **Cudzy kod w repozytorium.** Spec Kit dodał ok. 5 tys. linii skryptów. Zapytałem, co to jest, i zostawiłem je
  z jawną notką (na końcu tego dokumentu), bo w repozytorium chcę rozróżnić kod rozwiązania od narzędzia.

**Błędy agenta i co je złapało:**
- **Testy:**
  - generator zaostrzał atrybut, który sam przed chwilą dodał do kategorii (`duplicate key`); Flyway wycofał
    migrację, a test niezmienników na wygenerowanych danych wskazał przyczynę;
  - formularz był „zmieniony” po zmianie kategorii tam i z powrotem; poprawka to porównanie treści zamiast flagi
    `dirty`, z testem Vitest.
- **Przeglądarka:**
  - formularz był oznaczony jako zmieniony po zapisie;
  - 404 był ponawiany przez 3 s, bo reguła ponawiania obejmowała 4xx;
  - ponowne wybranie wartości w filtrze słownikowym czyściło filtr;
  - nieudany build zostawiał w kontenerze starą wersję. Od tego czasu redeploy idzie z `--force-recreate`
    i sprawdzam, czy build faktycznie się udał.
- **Ręczny test, którego testy automatyczne nie pokryły:**
  - `docker compose restart` w trakcie zmiany masowej na 23 068 produktach pokazał 279 produktów zapisanych, ale
    w raporcie nieprzetworzonych (wyniki zapisywane raz na partię, a zatrzymanie przerywało partię w połowie);
  - poprawka w osobnym commicie `fix(bulk): save partial batch results on shutdown`; ryzyko przy twardym zabiciu
    procesu jest [opisane w uproszczeniach](uproszczenia.md#zmiana-masowa), a nie ukryte;
  - ten błąd wyszedł, bo agent sam zgłosił, że restartu nie sprawdził ręcznie, choć zadanie miał odhaczone.
    Wymagam od niego raportowania tego, czego nie sprawdził.
- **Środowisko (Windows + WSL):** skrypt pomocniczy zapisał pliki w cp1250 zamiast UTF-8. Zmiany cofnięte
  i zrobione ponownie.

**Pomiar przed optymalizacją.** Agent ma skłonność do „rozwiązań na zapas” (dodatkowe indeksy, metoda partiowa
zapisu w zmianie masowej). Zasada: najpierw prosta wersja i pomiar na pełnych danych, a `perf(...)` tylko po
przekroczeniu progu. Wyniki:
- zmiana masowa: 23 068 produktów w 103 s (limit 5 min), lista i zapis formularza w trakcie < 50 ms;
- lista: najgorszy przypadek 64 ms.

Żadna optymalizacja nie była potrzebna.

**Zasada:** każdy wygenerowany fragment przeczytany i zrozumiany przed commitem — na rozmowie odpowiadam za każdą
linijkę. Katalogi `.specify/` i `.claude/skills/` wygenerował `specify init` (narzędzie, nie kod rozwiązania);
moje treści to konstytucja i katalog `specs/`.
