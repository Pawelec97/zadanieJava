# Architektura i kluczowe decyzje

[← README](../README.md)

Ten dokument opisuje, jak zbudowana jest aplikacja i dlaczego. Przy każdej decyzji podaję, co wybrałem, z jakiego
powodu i jakie warianty odrzuciłem. Pełne uzasadnienia z etapu planowania są w `specs/00X-*/research.md`.

**Spis treści**
1. [Jak zbudowana jest aplikacja](#1-jak-zbudowana-jest-aplikacja)
2. [Model danych](#2-model-danych)
3. [Produkt aktywny](#3-produkt-aktywny)
4. [Lista z filtrami](#4-lista-z-filtrami)
5. [Formularz produktu](#5-formularz-produktu)
6. [Zmiana masowa](#6-zmiana-masowa)
7. [Generator danych](#7-generator-danych)
8. [Testy](#8-testy)

---

## 1. Jak zbudowana jest aplikacja

Backend to jedna aplikacja Spring Boot podzielona na pakiety według obszarów: `category`, `attribute`,
`dictionary`, `product`, `bulk` (zmiana masowa) i `generator`, plus `common` na to, co wspólne (błędy walidacji,
404, obsługa wyjątków w API). Każdy obszar ma te same warstwy, więc wiadomo, gdzie czego szukać:

| Warstwa | Co zawiera |
|---|---|
| `web` | kontrolery REST; tylko tłumaczą HTTP na wywołanie serwisu |
| `web/dto` | rekordy żądań i odpowiedzi API, oddzielone od modelu wewnętrznego |
| `web/mapper` | mappery MapStruct: żądanie → komenda, wynik serwisu → odpowiedź |
| `service` | logika i transakcje; interfejs (`ProductService`) i implementacja (`ProductServiceImpl`) |
| `repository` | dostęp do bazy: Spring Data JPA do zapisu encji, JDBC (`Jdbc…Repository`) do zapytań pisanych ręcznie w SQL |
| `domain` | encje JPA i reguły bez zależności od Springa (np. „wartość jest wypełniona”, EAN) |

Kontroler woła tylko serwis swojego obszaru. Obszary korzystają z siebie nawzajem przez serwisy i repozytoria;
wyjątek to zmiana masowa, która w API używa tego samego formatu wartości atrybutu co formularz produktu. Nie ma osobnych
modułów Maven ani warstw portów i adapterów. Przy tej skali kosztowałyby więcej pracy, niż dają korzyści.

Frontend to aplikacja React, która rozmawia z backendem przez REST. Pliki są pogrupowane według ekranów:
`list/` (lista produktów), `form/` (formularz) i `bulk/` (zmiana masowa). Dane z API pobiera i odświeża
TanStack Query, formularz obsługuje React Hook Form z walidacją zod, a komponenty pochodzą z biblioteki Mantine.
W docker compose frontend i API serwuje nginx pod jednym adresem, więc nie trzeba konfigurować CORS.

Który plik za co odpowiada: [mapa kodu](mapa-kodu.md).

---

## 2. Model danych

### Jak to jest powiązane

- **Kategorie** tworzą drzewo o dowolnej głębokości. Produkt można przypisać tylko do kategorii, która nie ma
  podkategorii (liścia drzewa).
- **Atrybut** to cecha produktu, np. „wydawnictwo” albo „liczba stron”. Ma jeden z czterech typów: tekst, liczba,
  tak/nie albo wartość ze słownika. Może przyjmować jedną wartość lub kilka.
- Kategoria ma przypisane atrybuty, każdy jako wymagany albo opcjonalny. **Podkategoria dziedziczy atrybuty
  wszystkich kategorii nadrzędnych.**
- **Słownik** to lista dozwolonych wartości, np. lista wydawnictw. Atrybut typu „słownik” wskazuje, z którego
  słownika bierze wartości.
- **Produkt** ma EAN, nazwę, kategorię i status: aktywny (`ACTIVE`, widoczny w sklepie) albo szkic (`DRAFT`).
  Wartości jego atrybutów są w osobnej tabeli.

```mermaid
erDiagram
    category ||--o{ category : "kategoria nadrzędna"
    category ||--o{ category_attribute : ""
    attribute ||--o{ category_attribute : ""
    dictionary ||--o{ dictionary_value : ""
    dictionary |o--o{ attribute : "dla typu słownikowego"
    category ||--o{ product : ""
    product ||--o{ product_attribute_value : ""
    attribute ||--o{ product_attribute_value : ""
    dictionary_value |o--o{ product_attribute_value : ""
    bulk_job ||--o{ bulk_job_item : ""
    product ||--o{ bulk_job_item : ""
```

### Kolumny, które wymagają wyjaśnienia

| Tabela i kolumna | Co znaczy |
|---|---|
| `category.path` | ścieżka identyfikatorów od korzenia, np. `/1/5/23/` (kategoria 23 jest w 5, a 5 w 1) |
| `category.full_name_path` | ta sama ścieżka z nazwami, do wyświetlania i wyszukiwania kategorii |
| `category_attribute.required` | czy atrybut jest wymagany w tej kategorii |
| `dictionary_value.normalized_value` | wartość sprowadzona do jednej postaci (małe litery, bez zbędnych spacji); po niej baza wykrywa duplikaty |
| `product.required_filled`, `required_total` | ile wymaganych atrybutów produkt ma wypełnionych i ile ich wymaga kategoria |
| `product.version` | numer wersji, który chroni przed nadpisaniem cudzej zmiany |
| `product_attribute_value.value_text / value_num / value_bool / dict_value_id` | jedna kolumna na każdy typ wartości; wypełniona jest zawsze dokładnie jedna |
| `bulk_job`, `bulk_job_item` | zmiana masowa: definicja, status i liczniki oraz lista produktów, których dotyczy |

### Wartości atrybutów w osobnych wierszach

Każda wartość atrybutu to osobny wiersz w `product_attribute_value`. Wiersz ma osobną kolumnę na każdy typ
wartości i zawsze wypełniona jest dokładnie jedna z nich. Pilnuje tego ograniczenie `CHECK` w bazie. Atrybut
wielowartościowy zajmuje kilka wierszy.

**Dlaczego:** filtr „wydawnictwo X” i zmiana masowa działają na zwykłych wierszach z indeksem. Wartość słownikowa
ma klucz obcy do słownika, więc baza nie przyjmie nieistniejącej pozycji.

**Odrzucone:** kolumna JSONB z indeksem GIN. Zapis byłby prostszy, ale bez klucza obcego i bez typów spójność
trzeba by pilnować wyłącznie w kodzie.

### Drzewo kategorii jako materialized path

Każda kategoria przechowuje pełną ścieżkę od korzenia, np. `/1/5/23/` (wzorzec *materialized path*). Wszystkie
podkategorie kategorii 5 to te, których ścieżka zaczyna się od `/1/5/`, więc wystarczy zapytanie
`path LIKE '/1/5/%'`. Obsługuje je zwykły indeks na kolumnie `path`. Kolumna ma porządek sortowania `C`
(porównanie bajt po bajcie), dzięki czemu PostgreSQL może użyć indeksu do wyszukiwania po początku tekstu.

**Dlaczego:** filtr „kategoria z podkategoriami” to jedno proste zapytanie po indeksie, wykonywane przy każdym
wyświetleniu listy.

**Odrzucone:**
- *closure table* (osobna tabela wszystkich par przodek–potomek): więcej zapisów przy każdej zmianie drzewa;
- rekurencyjne zapytanie (`WITH RECURSIVE`): koszt przechodzenia drzewa przy każdym zapytaniu;
- rozszerzenie `ltree`: robi to samo, a wymaga dodatkowego rozszerzenia bazy.

### Atrybuty dziedziczone liczone zapytaniem

Atrybuty kategorii razem z odziedziczonymi pobiera jedno zapytanie
([`JdbcEffectiveAttributeRepository`](../backend/src/main/java/com/pawelec97/catalog/category/repository/JdbcEffectiveAttributeRepository.java)). Kategoria nadrzędna to taka, której ścieżka
jest początkiem ścieżki danej kategorii. Jeśli ten sam atrybut występuje na kilku poziomach, jest wymagany, gdy
choć jeden poziom oznacza go jako wymagany.

**Odrzucone:** kopiowanie przypisań atrybutów do wszystkich podkategorii. Każda zmiana kategorii nadrzędnej
wymagałaby aktualizacji kopii, a łatwo o niezgodność.

### Kompletność zapisywana przy produkcie

Przy każdym zapisie produktu liczę, ile wymaganych atrybutów jest wypełnionych, i zapisuję to w kolumnach
`required_filled` i `required_total`.

**Dlaczego:** lista pokazuje kompletność i filtruje po niej. Liczenie jej przy odczycie oznaczałoby grupowanie
około 4 mln wierszy wartości przy każdym wyświetleniu strony.

### Produkty tylko w kategoriach bez podkategorii

**Dlaczego:** produkt w kategorii pośredniej miałby niejasny zestaw atrybutów, a kompletność byłoby trudniej
policzyć. Regułę sprawdza logika domenowa przy zapisie.

### Słownik wspólny dla wielu atrybutów

Atrybut wskazuje słownik, z którego bierze wartości, więc ten sam słownik (np. wydawnictwa) może obsługiwać kilka
atrybutów. Unikalność wartości w słowniku zapewnia indeks na parze (słownik, wartość znormalizowana).

**Odrzucone:** osobny słownik dla każdego atrybutu, bo te same wartości byłyby powielone.

### EAN jako tekst

EAN jest przechowywany jako `varchar(13)`. Baza sprawdza, że to dokładnie 13 cyfr, a cyfrę kontrolną sprawdza
logika domenowa ([`Ean13`](../backend/src/main/java/com/pawelec97/catalog/product/domain/Ean13.java)).

**Odrzucone:** typ liczbowy, który gubi zera na początku. W wygenerowanych danych zerem zaczyna się 25 236 EAN-ów.

---

## 3. Produkt aktywny

**Produkt aktywny zawsze ma wypełnione wszystkie wymagane atrybuty swojej kategorii, łącznie z odziedziczonymi.**
Reguła musi działać tak samo niezależnie od tego, czy produkt zmienia się w formularzu, przez zmianę kategorii, czy
w zmianie masowej.

### Jedno miejsce zapisu

[`ProductService.save`](../backend/src/main/java/com/pawelec97/catalog/product/service/ProductServiceImpl.java) to jedyna
metoda, która zapisuje produkt. Wołają ją formularz, zmiana kategorii i zmiana masowa. W jednej transakcji:
1. sprawdza poprawność ([`ProductValidator`](../backend/src/main/java/com/pawelec97/catalog/product/service/ProductValidator.java)
   zbiera wszystkie błędy naraz, żeby pokazać je przy polach);
2. zapisuje wartości atrybutów;
3. przelicza kompletność;
4. aktualizuje datę modyfikacji i numer wersji produktu.

### Kiedy wartość jest wypełniona

Za wypełnione uznaję `false` i `0`. Za puste: pusty tekst, tekst z samych spacji, brak wartości i pustą listę.
Regułę zawiera [`AttributeValueRules`](../backend/src/main/java/com/pawelec97/catalog/product/domain/AttributeValueRules.java).
Ta sama reguła działa w generatorze danych i w formularzu
([`productForm.ts`](../frontend/src/form/productForm.ts)), a testy po obu stronach sprawdzają te same przypadki.

### Wersja produktu zmienia się przy każdej zmianie wartości

Wartości atrybutów są w osobnej tabeli. Gdyby ich zmiana nie aktualizowała wiersza produktu, numer wersji by się
nie zmienił, a dwie osoby edytujące tylko atrybuty mogłyby nadpisać sobie nawzajem zmiany.

### Zabezpieczenie w bazie

Nawet przy błędzie w kodzie baza nie przyjmie niekompletnego produktu aktywnego:
`CHECK (status <> 'ACTIVE' OR required_filled = required_total)` w
[`V1__schema.sql`](../backend/src/main/resources/db/migration/V1__schema.sql).

Osobny test sprawdza regułę na całej wygenerowanej bazie i po każdej zmianie masowej.

---

## 4. Lista z filtrami

### Zapytanie pisane ręcznie w SQL

Zapytanie listy ([`JdbcProductListRepository`](../backend/src/main/java/com/pawelec97/catalog/product/repository/JdbcProductListRepository.java))
składam ręcznie i wykonuję przez `NamedParameterJdbcTemplate`. Dzięki temu w kodzie jest dokładnie to zapytanie,
które sprawdzałem `EXPLAIN ANALYZE` (wyniki w [wydajnosc.md](wydajnosc.md)). Wartości filtrów zawsze trafiają do
zapytania jako parametry, a kolumna sortowania pochodzi z zamkniętej listy (enum), więc SQL injection nie jest
możliwe.

**Odrzucone:**
- jOOQ: generowanie kodu z bazy to za duży koszt dla jednego zapytania;
- JPA Specifications: mniej kontroli nad tym, jaki SQL powstanie.

### Filtr po wartości słownika

Filtr „wydawnictwo X” to warunek `EXISTS` sprawdzany po indeksie (atrybut, wartość, produkt).

**Odrzucone:** złączenie (`JOIN`). Przy atrybucie wielowartościowym produkt pojawiałby się na liście kilka razy.

### Wyszukiwanie

Fraza z 13 cyfr to dokładny EAN, z 7–12 cyfr to początek EAN-u. Pozostałe frazy (od 3 znaków) szukają fragmentu
nazwy przez indeks trigramowy (`pg_trgm`).

**Odrzucone:** Elasticsearch, bo przy tej skali nie jest potrzebny. Kiedy by się przydał, opisuję w
[uproszczeniach](uproszczenia.md#kafka-redis-i-elasticsearch).

### Sortowanie i stronicowanie

Sortowanie zawsze zawiera na końcu `id`. Bez tego produkty z tą samą wartością (np. tą samą nazwą) mogłyby
przeskakiwać między stronami.

Stronicowanie korzysta z `OFFSET` i dokładnej liczby wyników. Użytkownik widzi numery stron i może przejść od razu
do wybranej.

**Odrzucone:** stronicowanie kursorem (*keyset*), które nie pozwala przejść od razu na stronę N. Pomiary pokazały,
że `OFFSET` wystarcza (najgorszy przypadek 64 ms).

### Stan listy w adresie strony

Filtry, sortowanie i numer strony są w adresie URL. Odświeżenie strony i wysłany komuś link pokazują ten sam
widok. Przy nieprawidłowych parametrach lista wraca do ustawień domyślnych i informuje o tym użytkownika.

**Odrzucone:** zapis w `localStorage`, bo takiego widoku nie da się wysłać linkiem.

---

## 5. Formularz produktu

### Pola budowane z atrybutów kategorii

Formularz pokazuje atrybuty kategorii razem z odziedziczonymi, a rodzaj pola zależy od typu atrybutu. Słownik ma
50 000 wartości, więc nie jest ładowany w całości: pole podpowiada pasujące wartości w trakcie pisania.

### Równoczesna edycja

Formularz zapamiętuje numer wersji produktu z chwili otwarcia i wysyła go przy zapisie. Jeśli ktoś w tym czasie
zapisał produkt, backend odrzuca zapis z kodem `409`. Wpisane dane zostają w formularzu, a użytkownik może po
potwierdzeniu wczytać aktualną wersję.

Dwa zapisy w tej samej chwili, z tym samym numerem wersji, wyłapuje mechanizm wersji JPA (`@Version`). Sprawdza to
test z dwoma wątkami.

**Odrzucone:** nagłówki HTTP `ETag`/`If-Match`. Wymagają więcej kodu po obu stronach, a przy jednym kliencie
niczego nie dodają.

### Zmiana kategorii

Wartości atrybutów, których nowa kategoria nie przewiduje, są usuwane przy zapisie. Formularz wcześniej pokazuje,
które wartości znikną. Powrót do poprzedniej kategorii przed zapisem je przywraca.

Produkt aktywny musi mieć w tym samym zapisie komplet atrybutów nowej kategorii, inaczej użytkownik zobaczy błędy
przy polach. Może też w tym samym zapisie świadomie zmienić status na szkic. System nigdy sam nie zmienia statusu.

### Nowe pozycje dodawane z formularza

Użytkownik może dodać do słownika nową wartość prosto z formularza. Wartości różniące się tylko wielkością liter
lub spacjami są traktowane jako ta sama. Jeśli taka wartość już istnieje, formularz dostaje istniejącą pozycję
zamiast duplikatu. Działa to także wtedy, gdy dwie osoby dodają tę samą wartość w tej samej chwili, bo pilnuje
tego unikalny indeks w bazie (`INSERT … ON CONFLICT DO NOTHING` w
[`DictionaryServiceImpl`](../backend/src/main/java/com/pawelec97/catalog/dictionary/service/DictionaryServiceImpl.java)).

### Walidacja

O poprawności decyduje backend. Zwraca kod `400` z błędami przypisanymi do pól w formacie ProblemDetail
([`ApiExceptionHandler`](../backend/src/main/java/com/pawelec97/catalog/common/web/ApiExceptionHandler.java)), a formularz
pokazuje je przy odpowiednich polach. Frontend sprawdza format i wymagane pola tylko po to, żeby użytkownik
szybciej zobaczył błąd.

---

## 6. Zmiana masowa

Użytkownik zaznacza produkty na liście (pojedynczo albo wszystkie spełniające filtry) i ustawia jednemu atrybutowi
nową wartość. Operacja działa w tle, a jej postęp i raport są na osobnej stronie.

### Zadanie zapisane w tabeli

Zlecenie zmiany masowej trafia do tabeli `bulk_job`. Backend od razu odpowiada kodem `202` z numerem zadania,
a frontend co chwilę pyta o jego status. Zadania wykonuje proces w tle
([`BulkJobWorker`](../backend/src/main/java/com/pawelec97/catalog/bulk/service/BulkJobWorker.java), `@Scheduled`), który bierze najstarsze
oczekujące zadanie. Blokada `FOR UPDATE SKIP LOCKED` sprawia, że dwa procesy nie wezmą tego samego zadania.

**Dlaczego:** tabela daje status, postęp i raport bez dodatkowej infrastruktury.

**Odrzucone:** Kafka i Spring Batch, bo wymagają więcej infrastruktury lub konfiguracji, a nie dają tu nic ponad
tabelę.

### Produkty ustalone na starcie operacji

Przy przyjęciu zlecenia zapisuję identyfikatory wszystkich produktów, których dotyczy (`bulk_job_item`). Dla opcji
„wszystkie spełniające filtry” robi to jedno zapytanie `INSERT … SELECT` z tymi samymi warunkami co lista
([`BulkJobServiceImpl`](../backend/src/main/java/com/pawelec97/catalog/bulk/service/BulkJobServiceImpl.java)).

**Odrzucone:**
- przesyłanie identyfikatorów z przeglądarki, czyli nawet 25 tys. liczb w jednym żądaniu;
- stosowanie filtra w trakcie przetwarzania: zbiór produktów zmieniałby się w czasie trwania operacji.

### Zapis po jednym produkcie tym samym kodem co formularz

Każdy produkt zapisuje `ProductService.save`, we własnej transakcji
([`BulkProductUpdater`](../backend/src/main/java/com/pawelec97/catalog/bulk/service/BulkProductUpdater.java)). Obowiązuje więc ta sama walidacja co
w formularzu, a krótkie transakcje nie blokują pracy innych użytkowników.

**Odrzucone:** osobna, szybsza metoda zapisu wielu produktów naraz. Byłaby drugim miejscem zapisu, w którym
reguła produktu aktywnego mogłaby się rozejść z formularzem. Pomiar pokazał, że nie jest potrzebna: 23 068
produktów w 103 s przy limicie 5 minut.

### Częściowy sukces z raportem

Operacja zmienia to, co może, a resztę pomija z podanym powodem. Raport pokazuje, ile produktów zmieniono, ile
pominięto (z podziałem na powody) i ile się nie udało, z przykładami.

**Odrzucone:** zasada „wszystko albo nic”. Jeden niekompletny produkt blokowałby zmianę dla 25 tys. pozostałych.

### Przypadki szczególne

| Sytuacja | Co się dzieje | Dlaczego nie inaczej |
|---|---|---|
| Atrybut nie należy do kategorii produktu | produkt pominięty (`ATTRIBUTE_NOT_IN_CATEGORY`) | dodanie wartości mimo to złamałoby model |
| Czyszczenie wymaganego atrybutu w produkcie aktywnym | produkt pominięty (`REQUIRED_FOR_ACTIVE`), status bez zmian; w szkicach wartość jest czyszczona | automatyczna zmiana na szkic po cichu wycofywałaby produkty ze sklepu |
| Atrybut wielowartościowy | nowa wartość zastępuje wszystkie dotychczasowe; okno operacji o tym ostrzega | „dodaj do istniejących” to możliwy dalszy krok |
| Ktoś edytuje produkt w formularzu w trakcie operacji | operacja zmienia aktualny stan produktu i podbija wersję, więc wcześniej otwarty formularz dostanie `409`; przy kolizji w tej samej chwili operacja ponawia zapis raz, potem oznacza produkt jako „zmieniony równolegle” | |
| Restart aplikacji w trakcie operacji | przy zamykaniu proces kończy bieżący produkt i zapisuje wyniki; po starcie przerwana operacja ma status `INTERRUPTED` z dotychczasowymi wynikami | wznawiania nie ma, patrz [uproszczenia](uproszczenia.md#zmiana-masowa) |

---

## 7. Generator danych

Dane testowe (200 000 produktów) tworzy migracja Flyway napisana w Javie
([`V2__GenerateData`](../backend/src/main/java/com/pawelec97/catalog/generator/V2__GenerateData.java), pakiet
`generator`). Wykonuje się raz. Aplikacja jest
gotowa dopiero po załadowaniu danych, a przerwanie ładowania cofa transakcję, więc następny start zaczyna od nowa.

**Odrzucone:**
- kod uruchamiany przy starcie aplikacji (`ApplicationRunner`): sam musiałbym pilnować, żeby nie wykonał się drugi raz;
- skrypt SQL: trudno w nim uzyskać realistyczny rozkład danych.

Dane ładuję poleceniem `COPY`, najszybszym sposobem wstawiania dużych ilości danych do PostgreSQL. Indeksy listy
powstają dopiero po załadowaniu danych (migracje `V3` i `V4`), a na koniec `ANALYZE` aktualizuje statystyki.

**Odrzucone:** zwykłe wstawianie partiami przez JDBC. Jest prostsze, ale przy około 4 mln wierszy wartości
wydłużyłoby start.

Dane mają przypominać prawdziwy sklep: drzewo jest nierówne, kilka wartości słownika występuje bardzo często,
a 30% produktów to szkice. Są też EAN-y zaczynające się od zera i teksty z samych spacji, na których sprawdzam
regułę „wypełniony”. Liczby: [wydajnosc.md](wydajnosc.md).

---

## 8. Testy

Testy są tam, gdzie jest ryzyko, i działają na prawdziwym PostgreSQL (Testcontainers). Baza H2 zachowuje się
inaczej niż PostgreSQL, więc testy na niej nie potwierdziłyby, że zapytania i ograniczenia działają.

| Obszar | Test |
|---|---|
| Wygenerowane dane: żaden aktywny produkt bez kompletu, produkty tylko w liściach, zgodna kompletność | [`GeneratedDataInvariantsIT`](../backend/src/test/java/com/pawelec97/catalog/generator/GeneratedDataInvariantsIT.java) |
| Reguła produktu aktywnego, produkty tylko w liściach, „wypełniony”, EAN | [`ProductServiceIT`](../backend/src/test/java/com/pawelec97/catalog/product/service/ProductServiceIT.java), [`AttributeValueRulesTest`](../backend/src/test/java/com/pawelec97/catalog/product/domain/AttributeValueRulesTest.java), [`Ean13Test`](../backend/src/test/java/com/pawelec97/catalog/product/domain/Ean13Test.java) |
| API formularza, zmiana kategorii, `409`, **dwa zapisy w tej samej chwili** (jeden `200`, drugi `409`) | [`ProductApiIT`](../backend/src/test/java/com/pawelec97/catalog/product/web/ProductApiIT.java) |
| Filtry, sortowanie i stronicowanie listy | [`ProductListRepositoryIT`](../backend/src/test/java/com/pawelec97/catalog/product/repository/ProductListRepositoryIT.java) |
| Słownik: normalizacja, duplikaty, **równoczesne dodanie tej samej wartości** | [`DictionaryNormalizerTest`](../backend/src/test/java/com/pawelec97/catalog/dictionary/domain/DictionaryNormalizerTest.java), [`DictionaryServiceIT`](../backend/src/test/java/com/pawelec97/catalog/dictionary/service/DictionaryServiceIT.java) |
| Podpowiedzi słownika (dopasowanie, znaki specjalne we frazie) | [`AttributeServiceIT`](../backend/src/test/java/com/pawelec97/catalog/attribute/service/AttributeServiceIT.java) |
| **Zmiana masowa**: różne kategorie, aktywne i szkice, zastępowanie wartości, stała lista produktów, konflikt z formularzem, restart | [`BulkJobIT`](../backend/src/test/java/com/pawelec97/catalog/bulk/BulkJobIT.java) |
| Frontend: reguły formularza (kompletność, liczby z przecinkiem, dane wysyłane do API), parametry listy | Vitest: [`productForm.test.ts`](../frontend/src/form/productForm.test.ts), [`listParams.test.ts`](../frontend/src/list/listParams.test.ts) |
