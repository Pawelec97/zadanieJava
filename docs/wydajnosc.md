# Wydajność

[← README](../README.md)

Wszystkie pomiary wykonałem na pełnym wolumenie z treści zadania: **200 000 produktów, 500 kategorii,
300 atrybutów, 50 000 wartości słownika i 3 889 184 wartości atrybutów**. Baza zajmuje 519 MB. PostgreSQL 16
działał w docker compose pod WSL2.

**Spis treści**
1. [Najważniejsze wyniki](#1-najważniejsze-wyniki)
2. [Lista produktów](#2-lista-produktów)
3. [Indeksy](#3-indeksy)
4. [Formularz i zmiana masowa](#4-formularz-i-zmiana-masowa)
5. [Start aplikacji i generator danych](#5-start-aplikacji-i-generator-danych)

---

## 1. Najważniejsze wyniki

- Najwolniejsze zmierzone zapytanie listy trwa **64 ms**. Większość zapytań mieści się w kilku milisekundach.
- Zapis produktu z pełną walidacją trwa około **44 ms**.
- Zmiana masowa na **23 068 produktach** trwa **103 s** przy limicie 5 minut. W tym czasie lista i zapis
  formularza nadal odpowiadają w około 30 ms.
- **Żadna optymalizacja nie była potrzebna.** Najpierw zbudowałem prostą wersję, potem zmierzyłem ją na pełnych
  danych. Każdy indeks odpowiada zmierzonemu zapytaniu, nie ma indeksów dodanych na zapas.

---

## 2. Lista produktów

### Jak mierzyłem

Każde zapytanie listy sprawdziłem poleceniem `EXPLAIN ANALYZE`, które wykonuje zapytanie i pokazuje, jak baza
je zrealizowała. Skrypt: [`002-list.sql`](context/explain/002-list.sql), pełny wynik:
[`002-list-output.txt`](context/explain/002-list-output.txt).

Czasy to czas wykonania w bazie przy danych już wczytanych do pamięci. Lista wysyła dwa zapytania: jedno pobiera
stronę wyników, drugie liczy wszystkie wyniki (do numerów stron). Mierzyłem oba.

### Wyniki

W nawiasie liczba produktów spełniających filtr.

| Przypadek | Strona wyników | Liczba wyników | Jak baza to wykonuje |
|---|---|---|---|
| Bez filtrów (200 000) | 0,4 ms | 18 ms | czyta indeks daty modyfikacji od najnowszych i kończy po jednej stronie; liczbę wyników liczy z samego indeksu |
| Największa kategoria główna (69 884) | 0,7 ms | 11 ms | czyta indeks daty i dla każdego produktu sprawdza kategorię; liczbę wyników liczy z indeksu kategorii |
| Najczęstsza wartość słownika (23 068) | 7,6 ms | 34 ms | czyta indeks daty i sprawdza wartość w indeksie słownikowym; liczbę wyników liczy z indeksu słownikowego |
| Rzadka wartość słownika (1) | 0,07 ms | 0,02 ms | odczyt z samego indeksu słownikowego |
| Częsta fraza „kar” (3 921) | 7,0 ms | 3,8 ms | znajduje nazwy indeksem trigramowym i sortuje tylko tyle, ile potrzeba na jedną stronę |
| Rzadka fraza „karomi” (19) | 0,6 ms | 0,4 ms | jak wyżej |
| Dokładny EAN / pierwsze 7 cyfr EAN-u | 0,03 / 0,02 ms | — | indeks unikalny EAN; początek EAN-u to zakres wartości w tym samym indeksie |
| Kategoria + szkice + wartość słownika | 23 ms | 21 ms | łączy wyniki z indeksu słownikowego z produktami i sortuje jedną stronę |
| Strona 100, bez filtrów | 4,8 ms | — | ten sam indeks daty, ale baza pomija 4 950 wierszy (`OFFSET`) |
| Strona 100, największa kategoria, sortowanie po nazwie | 10,7 ms | — | czyta indeks nazwy |
| **Strona 100, najczęstsza wartość słownika, sortowanie po nazwie** | **64 ms** | — | **najwolniejszy przypadek:** sortuje 23 068 wierszy, żeby dojść do setnej strony |
| Podpowiedzi słownika na 25 000 wartości, fraza „ka” | 5,6 ms | — | przegląda cały słownik i wybiera najlepsze dopasowania |

Pełna droga przez nginx, od żądania przeglądarki do odpowiedzi, zajmuje 10–180 ms.

### Co wynika z planów zapytań

- **Baza źle szacuje popularne wartości słownika.** Dla najczęstszej wartości spodziewa się 1 618 produktów,
  a jest ich 23 068. Podobnie przy frazie „kar”: spodziewa się 20 wyników, a jest 3 921. Powodem jest bardzo
  nierówny rozkład wartości. Przy obecnym wolumenie plany i tak są dobre. Przy większym zwiększyłbym dokładność
  statystyk kolumny `dict_value_id` (`ALTER TABLE … SET STATISTICS`).
- **Najdroższe są dalekie strony przy szerokim filtrze i sortowaniu innym niż indeks.** Baza musi wtedy posortować
  wszystkie pasujące wiersze, żeby pominąć poprzednie strony. Przy większych danych zastąpiłbym `OFFSET`
  stronicowaniem kursorem (*keyset*), patrz [uproszczenia](uproszczenia.md#lista).

---

## 3. Indeksy

| Indeks | Po co |
|---|---|
| `ix_product_modified_id (modified_at, id)` | domyślne sortowanie listy, od najnowszych |
| `ix_product_name_id (name, id)` | sortowanie po nazwie |
| `ix_product_name_trgm` (GIN, `pg_trgm`) | wyszukiwanie fragmentu nazwy |
| `ix_product_category (category_id)` | filtr kategorii |
| `ix_pav_attribute_dict_value_product (attribute_id, dict_value_id, product_id)` | filtr „atrybut = wartość ze słownika”; obejmuje tylko wiersze z wartością słownikową, więc jest mniejszy |
| unikalny na `product.ean` | wyszukiwanie po EAN i po jego początku |
| unikalny na `category.path` | filtr kategorii z podkategoriami (`path LIKE '/1/5/%'`); działa dzięki porządkowi sortowania `C` |

Indeksy sortowania mają na końcu `id`, tak samo jak zapytanie. Dzięki temu baza czyta wiersze w gotowej
kolejności i nie musi ich sortować.

---

## 4. Formularz i zmiana masowa

| Operacja | Czas | Wymaganie ze specyfikacji |
|---|---|---|
| Odczyt produktu z 23 atrybutami | ~5 ms | ≤ 1 s |
| Pobranie pól formularza dla kategorii | ~7 ms | ≤ 1 s |
| Zapis produktu z pełną walidacją | ~44 ms | ≤ 1 s |
| Podpowiedzi słownika (25 000 wartości) | ~15 ms | ≤ 300 ms |
| Przyjęcie zmiany masowej na 23 068 produktów (sprawdzenie i zapis listy produktów) | 0,9 s | ≤ 2 s |
| Wykonanie tej zmiany masowej (około 4,5 ms na produkt, postęp odświeżany co około 2 s) | **103 s** | ≤ 5 min |
| Wyświetlenie listy w trakcie zmiany masowej | ~30 ms | ≤ 1 s |
| Zapis formularza w trakcie zmiany masowej | ~27 ms | ≤ 1 s |

Zmiana masowa zapisuje każdy produkt w osobnej, krótkiej transakcji, więc nie blokuje pracy innych użytkowników.
Dlatego wystarcza jej ta sama metoda zapisu co formularzowi (`ProductService.save`). Szybsza metoda zapisująca
wiele produktów naraz nie była potrzebna (uzasadnienie w
[architekturze](architektura.md#każdy-produkt-zapisywany-osobno-tą-samą-metodą-co-formularz)).

---

## 5. Start aplikacji i generator danych

| Etap | Czas |
|---|---|
| Generator danych (migracja `V2`, ładowanie przez `COPY`) | 54–58 s |
| Pierwszy start, od `docker compose up` do gotowej aplikacji | 65–72 s |
| Kolejne starty (dane już są, Flyway nic nie robi) | ~5 s |

Szczegółowe notatki z pomiarów: [`readme-notes.md`](context/readme-notes.md).

### Jak wyglądają wygenerowane dane

- Drzewo kategorii ma do 6 poziomów, a kategorie bez podkategorii leżą na 5 różnych poziomach.
- Wartości słownika są rozłożone bardzo nierówno (rozkład Zipfa): 1% najczęstszych wartości to 68,6% wszystkich
  użyć. Tak wygląda np. rozkład wydawnictw w prawdziwym sklepie.
- 30% produktów to szkice, z czego 80% nie ma kompletu wymaganych atrybutów.
- 25 236 EAN-ów zaczyna się od zera.
