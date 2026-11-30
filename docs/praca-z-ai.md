# Praca z AI

[← README](../README.md)

**Spis treści**
1. [Podsumowanie](#1-podsumowanie)
2. [Proces pracy](#2-proces-pracy)
3. [Decyzje](#3-decyzje)
4. [Zakres pracy agenta](#4-zakres-pracy-agenta)
5. [Defekty wykryte w trakcie pracy](#5-defekty-wykryte-w-trakcie-pracy)
6. [Najpierw pomiar, potem optymalizacja](#6-najpierw-pomiar-potem-optymalizacja)
7. [Zasady pracy](#7-zasady-pracy)

---

## 1. Podsumowanie

- Kod powstał z pomocą agenta Claude Code. Pracę porządkował GitHub Spec Kit: specyfikacja, plan, zadania,
  implementacja.
- Decyzje architektoniczne i projektowe podejmowałem sam, łącznie około 35. Agent przygotowywał warianty
  z konsekwencjami i rekomendacją.
- Błędy w kodzie wykrywały przede wszystkim testy automatyczne i sprawdzenie w przeglądarce. Najpoważniejszy
  wykrył dopiero ręczny test restartu aplikacji w trakcie zmiany masowej.
- Każdy wygenerowany fragment przeczytałem i zrozumiałem przed commitem.

---

## 2. Proces pracy

**Narzędzia:** Claude Code (agent pracujący bezpośrednio w repozytorium) i GitHub Spec Kit 1.4.6, czyli zestaw
poleceń do pracy w stylu *Spec-Driven Development*: najpierw specyfikacja, potem kod.

Zadanie podzieliłem na cztery części (`specs/001`–`004`): model danych z generatorem, listę produktów, formularz
i zmianę masową. Każda część przeszła te same etapy:

1. **`specify`:** opis wymagań bez odniesień do technologii, na podstawie treści zadania.
2. **`clarify`:** pytania o niejasności i moje odpowiedzi, zapisane w sekcji *Clarifications* specyfikacji.
3. **`plan`:** kluczowe decyzje podejmowałem ja (tabela w [`decisions.md`](context/decisions.md)), a agent
   rozpisywał je w `research.md`, `data-model.md` i kontraktach API.
4. **`tasks` i implementacja:** małe porcje, każda zakończona przechodzącymi testami i commitem. Przegląd kodu
   robiłem na historii commitów, a uwagi trafiały do kolejnego commitu `fix(...)`. Historia nie jest spłaszczona.

Ramy dla agenta wyznaczały dwa dokumenty:
- **konstytucja projektu** (`.specify/memory/constitution.md`): reguła produktu aktywnego w jednym miejscu,
  backend jako źródło prawdy walidacji, pomiary na pełnych danych, testy w miejscach ryzyka;
- **[`CLAUDE.md`](../CLAUDE.md)**: zasady techniczne, m.in. brak zapisu dużych wolumenów przez `saveAll`, brak
  zapytań w pętli (N+1), poprawna reguła wypełnienia wartości (`0` i `false` są wartościami) oraz przyjęty
  układ kodu backendu.

Po zakończeniu czterech części przebudowałem organizację backendu (opis w §3). Zmiana objęła cały kod serwera,
dlatego przeprowadziłem ją w pięciu porcjach: część wspólna, produkt, zmiana masowa, pozostałe obszary,
dokumentacja. Po każdej porcji przechodził pełny zestaw 95 testów. Na końcu aplikacja została zbudowana
i uruchomiona w `docker compose` i sprawdzona przez API i w przeglądarce.

---

## 3. Decyzje

Przy każdej decyzji agent przedstawiał 2–3 warianty z konsekwencjami i rekomendacją, po jednej decyzji naraz.
Decyzji było około 35:
- 12 decyzji o modelu, zasadach i strukturze kodu w [`decisions.md`](context/decisions.md);
- 4–5 odpowiedzi na pytania `clarify` w każdej specyfikacji;
- decyzje z planów części 002, 003 i 004;
- decyzje o sposobie pracy, np. wybór biblioteki Mantine i zasady commitów.

Większość rekomendacji przyjąłem. Ich uzasadnienia i odrzucone warianty są w repozytorium, a najważniejsze
opisuję w [architekturze](architektura.md). W dwóch sprawach wybrałem inaczej, niż rekomendował agent:

- **Commity bez dopisku `Co-Authored-By`.** Wcześniejsza historia go nie miała, a udział AI opisuje ten dokument.
- **Struktura backendu.** Agent rekomendował płaskie pakiety według obszarów, bez interfejsów serwisów,
  osobnych DTO i MapStruct, argumentując mniejszą liczbą klas. Wybrałem układ, w którym każdy obszar ma te same
  warstwy (`web`, `web/dto`, `web/mapper`, `service`, `repository`, `domain`), serwisy i repozytoria JDBC
  mają interfejsy, a mapowanie DTO wykonuje MapStruct. Priorytetem była czytelność: osoba przeglądająca kod
  od razu wie, gdzie szukać kontrolera, reguły czy zapytania. Szczegóły w
  [architekturze](architektura.md#1-jak-zbudowana-jest-aplikacja).

---

## 4. Zakres pracy agenta

Agent był najbardziej przydatny przy:
- rozpisywaniu wariantów decyzji razem z konsekwencjami;
- powtarzalnym kodzie: mapowaniach, kontrolerach, formularzach, DTO;
- testach integracyjnych, zwłaszcza przy przygotowaniu danych testowych;
- pomiarach `EXPLAIN ANALYZE` na pełnych danych;
- sprawdzaniu każdej części w przeglądarce według scenariusza z `quickstart.md`;
- mechanicznych zmianach w wielu plikach, np. przy przenoszeniu klas między pakietami.

Decyzje o modelu danych, zakresie i strukturze kodu pozostawały po mojej stronie.

---

## 5. Defekty wykryte w trakcie pracy

| Błąd | Jak został wykryty | Poprawka |
|---|---|---|
| Generator oznaczał jako wymagany atrybut, który przed chwilą sam dodał do tej kategorii (błąd `duplicate key`) | test reguł na wygenerowanych danych; Flyway wycofał migrację | generator zaostrza tylko atrybuty odziedziczone |
| Formularz był oznaczony jako zmieniony po zmianie kategorii tam i z powrotem | test Vitest | porównanie treści formularza zamiast flagi „zmieniony” (`dirty`) |
| Formularz był oznaczony jako zmieniony po udanym zapisie | sprawdzenie w przeglądarce | poprawione wczytywanie stanu po zapisie |
| Błąd `404` był ponawiany przez 3 s | sprawdzenie w przeglądarce | błędy `4xx` nie są ponawiane; ponawiane jest tylko oczekiwanie na start backendu |
| Ponowne wybranie wartości w filtrze słownikowym czyściło filtr | sprawdzenie w przeglądarce | poprawiony wybór wartości |
| Nieudany build zostawiał w kontenerze starą wersję aplikacji | sprawdzenie w przeglądarce (`404` na nowym endpoincie) | przebudowa zawsze z `--force-recreate` i weryfikacja wyniku buildu |
| Skrypt pomocniczy zapisał pliki w kodowaniu cp1250 zamiast UTF-8 | kontrola zmian przed commitem | zmiany cofnięte i wykonane ponownie |
| Po przeniesieniu klas do nowych pakietów w katalogu `target/` zostały skompilowane klasy ze starych lokalizacji i kontekst aplikacji nie startował | testy integracyjne | testy po zmianach struktury zawsze z `mvn clean` |
| Po przebudowie backendu mapa kodu opisywała tylko główne klasy, a dwa odnośniki wskazywały niewłaściwe nagłówki | przegląd dokumentacji | mapa wymienia każdy plik według obszaru i warstwy; odnośniki poprawione |
| **Po restarcie w trakcie zmiany masowej raport się nie zgadzał** | **ręczny test restartu** | **osobny commit `fix(bulk)`, opis niżej** |

### Błąd, którego nie wykryły testy automatyczne

Test restartu w trakcie zmiany masowej był w planie, ale w pierwszym przebiegu nie został wykonany ręcznie.
Po jego wykonaniu (`docker compose restart` backendu w trakcie operacji na 23 068 produktach) raport pokazał
279 produktów zmienionych w bazie, ale oznaczonych jako nieprzetworzone.

**Przyczyna:** wyniki zapisują się raz na partię 500 produktów, a zatrzymanie aplikacji przerywało partię
w połowie. Test `BulkJobIT` sprawdzał tylko, czy operacja otrzymuje status „przerwana”.

**Poprawka:** commit `fix(bulk): save partial batch results on shutdown`. Przy zamykaniu aplikacji proces kończy
bieżący produkt i zapisuje wyniki przetworzonej części partii. Ryzyko pozostające przy nagłym zabiciu procesu
opisuję w [uproszczeniach](uproszczenia.md#zmiana-masowa).

Wniosek dla procesu: raport z każdej porcji zawiera listę rzeczy, które nie zostały sprawdzone, a nie tylko
listę wykonanych zmian.

---

## 6. Najpierw pomiar, potem optymalizacja

Agent proponował rozwiązania na zapas, np. dodatkowe indeksy i osobną metodę zapisu wielu produktów w zmianie
masowej. Przyjąłem zasadę: najpierw prosta wersja i pomiar na pełnych danych, a optymalizacja (commit
`perf(...)`) dopiero wtedy, gdy wynik przekroczy wymaganie.

Wyniki:
- zmiana masowa na 23 068 produktach: 103 s przy limicie 5 minut; lista i zapis formularza w tym czasie poniżej
  50 ms;
- lista produktów: najwolniejszy przypadek 64 ms.

Żadna optymalizacja nie była potrzebna. Szczegóły: [wydajność](wydajnosc.md).

---

## 7. Zasady pracy

- **Każdy wygenerowany fragment przeczytany i zrozumiany przed commitem.** Odpowiadam za każdą linijkę.
- **Małe porcje zakończone zielonymi testami i commitem**, także przy zmianach struktury kodu.
- **Raport z porcji obejmuje to, czego nie sprawdzono**, a nie tylko to, co zrobiono.
- **Kod rozwiązania oddzielony od narzędzia.** Katalogi `.specify/` i `.claude/skills/` wygenerowało polecenie
  `specify init` ze Spec Kit i nie są kodem rozwiązania. Moje treści w tym obszarze to konstytucja i katalog
  `specs/`.

Szczegółowe notatki z sesji: [`ai-notes.md`](context/ai-notes.md).
