# Praca z AI

[← README](../README.md)

**Spis treści**
1. [W skrócie](#1-w-skrócie)
2. [Narzędzia i proces](#2-narzędzia-i-proces)
3. [Kto podejmował decyzje](#3-kto-podejmował-decyzje)
4. [Gdzie AI pomogło najbardziej](#4-gdzie-ai-pomogło-najbardziej)
5. [Gdzie korygowałem agenta](#5-gdzie-korygowałem-agenta)
6. [Błędy agenta i co je wyłapało](#6-błędy-agenta-i-co-je-wyłapało)
7. [Pomiar przed optymalizacją](#7-pomiar-przed-optymalizacją)
8. [Zasady, których pilnowałem](#8-zasady-których-pilnowałem)

---

## 1. W skrócie

- Kod pisał agent Claude Code, a pracę porządkował GitHub Spec Kit: najpierw specyfikacja, potem plan, zadania
  i implementacja.
- Decyzje podejmowałem ja, w sumie około 35. Agent przedstawiał warianty z konsekwencjami, a ja wybierałem.
- Większość błędów agenta wyłapały testy i sprawdzanie w przeglądarce. Jeden, najpoważniejszy, znalazł dopiero
  ręczny restart aplikacji w trakcie zmiany masowej.
- Każdy wygenerowany fragment przeczytałem i zrozumiałem przed commitem.

---

## 2. Narzędzia i proces

**Narzędzia:** Claude Code (agent pracujący bezpośrednio w repozytorium) i GitHub Spec Kit 1.4.6, czyli zestaw
poleceń do pracy w stylu *Spec-Driven Development*: najpierw specyfikacja, dopiero potem kod.

Zadanie podzieliłem na cztery części (`specs/001`–`004`): model danych z generatorem, listę, formularz i zmianę
masową. Każda przeszła te same kroki:

1. **`specify`:** opis, co ma działać i dlaczego, bez technologii, na podstawie treści zadania.
2. **`clarify`:** agent zadaje pytania o niejasności, a ja odpowiadam. Odpowiedzi są zapisane w sekcji
   *Clarifications* każdej specyfikacji.
3. **`plan`:** kluczowe decyzje architektoniczne podejmowałem ja (tabela w [`decisions.md`](context/decisions.md)),
   a agent rozpisywał je w `research.md`, `data-model.md` i kontraktach API.
4. **`tasks` i implementacja:** praca małymi porcjami. Każda porcja kończyła się przechodzącymi testami
   i commitem. Review robiłem na historii commitów, a poprawki szły kolejnym commitem `fix(...)`. Dlatego
   historia nie jest spłaszczona.

Ramy dla agenta wyznaczały dwa dokumenty:
- **konstytucja projektu** (`.specify/memory/constitution.md`): reguła produktu aktywnego w jednym miejscu,
  backend decyduje o poprawności danych, pomiary na pełnych danych, testy tam, gdzie jest ryzyko, prostota
  zamiast abstrakcji;
- **[`CLAUDE.md`](../CLAUDE.md)**: twarde zakazy, m.in. zapisywania dużych ilości danych przez `saveAll`,
  zapytań w pętli (N+1), sprawdzania wypełnienia przez `!value` (które uznaje `0` i `false` za puste) i abstrakcji
  „na przyszłość”.

---

## 3. Kto podejmował decyzje

Przy każdej decyzji agent pokazywał 2–3 warianty z konsekwencjami i rekomendacją, po jednej decyzji naraz.
Wybierałem ja. Decyzji było około 35:
- 11 decyzji o modelu i zasadach w [`decisions.md`](context/decisions.md);
- 4–5 odpowiedzi na pytania `clarify` w każdej specyfikacji;
- decyzje z planów części 002, 003 i 004;
- kilka decyzji o sposobie pracy, np. wybór biblioteki Mantine czy zasady commitów.

Rekomendację agenta odrzuciłem tylko raz: proponował dopisek `Co-Authored-By` w commitach, a ja wybrałem commity
bez dopisków. Pozostałe rekomendacje przyjąłem świadomie. Ich uzasadnienia i odrzucone warianty są zapisane
w repozytorium, a najważniejsze opisuję w [architekturze](architektura.md).

---

## 4. Gdzie AI pomogło najbardziej

- Szybkie rozpisanie wariantów decyzji razem z ich konsekwencjami.
- Powtarzalny kod: mapowania, kontrolery, formularze.
- Testy integracyjne, zwłaszcza przygotowanie danych testowych.
- Pomiary `EXPLAIN ANALYZE` na pełnych danych.
- Sprawdzanie każdej części w przeglądarce według scenariusza z `quickstart.md`.

---

## 5. Gdzie korygowałem agenta

| Sytuacja | Co zrobiłem | Efekt |
|---|---|---|
| Na starcie agent w kilka minut zainstalował Spec Kit i napisał konstytucję | zatrzymałem go pytaniem „co teraz robimy i dlaczego?” | od tej chwili najpierw plan, potem decyzje po jednej, dopiero potem kod |
| W specyfikacji 001 drzewo kategorii miało „dowolną głębokość (do 6 poziomów)” | zapytałem, skąd 6 poziomów | okazało się, że agent pomylił parametr generatora danych z ograniczeniem modelu; poprawione przed planem, więc schemat nie ogranicza głębokości |
| Przy zmianie masowej agent proponował partie po 500 produktów i pełną listę pominiętych | przypomniałem moje wcześniejsze notatki w [`pitfalls.md`](context/pitfalls.md) | zadanie zapisane w tabeli i liczniki według powodów zamiast listy dziesiątek tysięcy błędów; z tego wyszła osobna decyzja o procesie w tle (`@Scheduled` zamiast `@Async`) |
| Spec Kit dodał do repozytorium około 5 tys. linii cudzych skryptów | zapytałem, co to za pliki | zostawiłem je z wyraźną informacją, że to narzędzie, a nie kod rozwiązania ([niżej](#8-zasady-których-pilnowałem)) |

---

## 6. Błędy agenta i co je wyłapało

| Błąd | Co go wyłapało | Poprawka |
|---|---|---|
| Generator oznaczał jako wymagany atrybut, który przed chwilą sam dodał do tej kategorii (błąd `duplicate key`) | test reguł na wygenerowanych danych; Flyway wycofał migrację | generator zaostrza tylko atrybuty odziedziczone |
| Formularz był oznaczony jako zmieniony po zmianie kategorii tam i z powrotem | test Vitest | porównanie treści formularza zamiast flagi „zmieniony” (`dirty`) |
| Formularz był oznaczony jako zmieniony po udanym zapisie | sprawdzenie w przeglądarce | poprawione wczytywanie stanu po zapisie |
| Błąd `404` był ponawiany przez 3 s | sprawdzenie w przeglądarce | błędy `4xx` nie są ponawiane; ponawiane jest tylko oczekiwanie na start backendu |
| Ponowne wybranie wartości w filtrze słownikowym czyściło filtr | sprawdzenie w przeglądarce | poprawiony wybór wartości |
| Nieudany build zostawiał w kontenerze starą wersję aplikacji | sprawdzenie w przeglądarce (`404` na nowym endpoincie) | przebudowa zawsze z `--force-recreate` i sprawdzenie, czy build się udał |
| Skrypt pomocniczy zapisał pliki w kodowaniu cp1250 zamiast UTF-8 | agent sam to zauważył | zmiany cofnięte i zrobione ponownie |
| **Po restarcie w trakcie zmiany masowej raport się nie zgadzał** | **dopiero ręczny test** | **osobny commit `fix(bulk)`, opis niżej** |

### Błąd, którego nie wyłapały testy automatyczne

Agent zgłosił, że zadanie z restartem ma odhaczone, ale restartu nie sprawdził ręcznie. Poprosiłem, żeby to
zrobił. Restart backendu (`docker compose restart`) w trakcie zmiany masowej na 23 068 produktach pokazał
279 produktów, które zostały zmienione, ale w raporcie figurowały jako nieprzetworzone.

**Przyczyna:** wyniki zapisują się raz na partię 500 produktów, a zatrzymanie aplikacji przerywało partię
w połowie. Test `BulkJobIT` sprawdzał tylko, czy operacja dostaje status „przerwana”.

**Poprawka:** commit `fix(bulk): save partial batch results on shutdown`. Przy zamykaniu aplikacji proces kończy
bieżący produkt i zapisuje wyniki części partii. Ryzyko, które zostaje przy nagłym zabiciu procesu, opisuję
w [uproszczeniach](uproszczenia.md#zmiana-masowa).

Od tej pory wymagam od agenta, żeby raportował, czego nie sprawdził.

---

## 7. Pomiar przed optymalizacją

Agent ma skłonność do rozwiązań „na zapas”: proponował dodatkowe indeksy i osobną, szybszą metodę zapisu wielu
produktów w zmianie masowej. Przyjąłem zasadę: najpierw prosta wersja i pomiar na pełnych danych, a optymalizacja
(commit `perf(...)`) dopiero wtedy, gdy wynik przekroczy wymaganie.

Wyniki:
- zmiana masowa na 23 068 produktach: 103 s przy limicie 5 minut; lista i zapis formularza w tym czasie poniżej
  50 ms;
- lista produktów: najwolniejszy przypadek 64 ms.

Żadna optymalizacja nie była potrzebna. Szczegóły: [wydajność](wydajnosc.md).

---

## 8. Zasady, których pilnowałem

- **Każdy wygenerowany fragment przeczytany i zrozumiany przed commitem.** Na rozmowie odpowiadam za każdą
  linijkę.
- **Agent raportuje, czego nie sprawdził**, a nie tylko co zrobił.
- **Kod rozwiązania oddzielony od narzędzia.** Katalogi `.specify/` i `.claude/skills/` wygenerowało polecenie
  `specify init` ze Spec Kit. To nie jest kod rozwiązania. Moje treści w tym obszarze to konstytucja i katalog
  `specs/`.

Szczegółowe notatki z sesji, z datami i cytatami: [`ai-notes.md`](context/ai-notes.md).
