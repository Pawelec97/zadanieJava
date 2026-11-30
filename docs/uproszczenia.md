# Uproszczenia i co dalej

[← README](../README.md)

Zadanie miało zająć jeden dzień pracy, więc część rzeczy świadomie uprościłem. Przy każdym uproszczeniu piszę,
co z niego wynika i co zrobiłbym dalej.

**Spis treści:** [Infrastruktura, której świadomie nie ma](#infrastruktura-której-świadomie-nie-ma) ·
[Model danych](#model-danych) · [Lista](#lista) · [Formularz](#formularz) · [Zmiana masowa](#zmiana-masowa) ·
[Pozostałe](#pozostałe)

---

## Infrastruktura, której świadomie nie ma

Przy tej skali każde z tych narzędzi kosztowałoby więcej pracy i utrzymania, niż by dało. Poniżej opisuję,
w jakiej sytuacji bym je dodał.

### Elasticsearch lub OpenSearch

**Kiedy:** gdy wyszukiwanie ma rozumieć polską odmianę słów, literówki i synonimy, pokazywać liczby produktów
przy każdym filtrze (fasety) albo obsłużyć miliony produktów.

**Jak:** jako osobna kopia danych tylko do wyszukiwania, aktualizowana na podstawie zdarzeń o zmianach produktów
lub bezpośrednio ze zmian w bazie (CDC). Źródłem prawdy zostaje PostgreSQL.

### Kafka

**Kiedy:** gdy inne systemy (sklep, wyszukiwarka, marketplace'y) muszą dowiadywać się o zmianach produktów, np.
o aktywacji produktu.

**Jak:** zdarzenie zapisywane w tabeli w tej samej transakcji co produkt i stamtąd wysyłane do Kafki (wzorzec
*transactional outbox*). Dzięki temu zdarzenie nie zginie ani nie zostanie wysłane, gdy zapis się nie uda.

Kafki nie użyłbym jako kolejki zmiany masowej. Tabela w bazie daje status, postęp i raport bez dodatkowej
infrastruktury.

### Redis

**Kiedy:** gdy aplikacja działa w kilku instancjach i warto trzymać w pamięci drzewo kategorii oraz definicje
atrybutów, które rzadko się zmieniają. Przy jednej instancji wystarczyłaby pamięć podręczna w samej aplikacji
(np. biblioteka Caffeine).

---

## Model danych

### Nie ma edycji drzewa kategorii ani definicji atrybutów

Kategorie i atrybuty tworzy generator danych. Gdyby trzeba je było edytować, pojawiłyby się dwa problemy:
- **Nowy wymagany atrybut.** Nie można go od razu oznaczyć jako wymaganego, bo aktywne produkty bez tej wartości
  złamałyby regułę. Bezpieczna kolejność: dodać atrybut jako opcjonalny, uzupełnić wartości zmianą masową,
  dopiero potem oznaczyć go jako wymagany. System powinien blokować ten ostatni krok, dopóki jest choć jeden
  aktywny produkt bez wartości.
- **Przeniesienie gałęzi drzewa.** Trzeba przepisać ścieżki (`path`) wszystkich kategorii w gałęzi i przeliczyć
  kompletność ich produktów, bo zmieniają się odziedziczone atrybuty.

### Podkategoria może tylko zaostrzyć wymaganie atrybutu

Jeśli atrybut jest opcjonalny w kategorii nadrzędnej, podkategoria może go oznaczyć jako wymagany, ale nie
odwrotnie. Pilnuje tego generator i test na całej bazie, a nie API, bo API nie pozwala edytować kategorii.

### Tylko EAN-13

EAN-8 i GTIN-14 mają ten sam algorytm cyfry kontrolnej, różnią się tylko długością. Dodanie ich to niewielka
zmiana w [`Ean13`](../backend/src/main/java/com/pawelec97/catalog/product/Ean13.java) i w ograniczeniu w bazie.

### Generator wykonuje się tylko raz

Generator to migracja Flyway, więc po zmianie jego kodu trzeba usunąć bazę: `docker compose down -v`.

---

## Lista

### Sortowanie po nazwie nie uwzględnia polskich reguł

Nazwy są sortowane według ustawień bazy (`en_US.utf8`), a nie polskiej normy. **Dalej:** polski porządek
sortowania ICU (`pl-x-icu`) w indeksie nazwy i w zapytaniu.

### Dokładna liczba wyników i stronicowanie przez `OFFSET`

Przy obecnych danych to wystarcza (najwolniejszy przypadek 64 ms, patrz [wydajność](wydajnosc.md)). Przy
milionach produktów dokładne liczenie wyników i pomijanie wielu wierszy stałoby się za wolne. **Dalej:** liczba
szacowana („ponad 10 000”) i stronicowanie kursorem (*keyset*) po kolumnie sortowania i `id`.

### Filtr słownikowy przyjmuje jedną parę (atrybut, wartość)

**Dalej:** kilka par to kolejne warunki `EXISTS` korzystające z tego samego indeksu.

### Wyszukiwanie nie rozumie odmiany słów ani literówek

Indeks trigramowy (`pg_trgm`) znajduje fragmenty nazw, ale „książki” nie znajdzie „książka”. **Dalej:**
Elasticsearch, patrz [wyżej](#elasticsearch-lub-opensearch).

### Filtr kategorii to lista ścieżek, a nie drzewo

Użytkownik wybiera kategorię z listy około 500 pełnych ścieżek, którą może przeszukiwać wpisując fragment
nazwy. Nie ma widoku rozwijanego drzewa.

### Link do widoku zapisuje filtry, a nie wyniki

Osoba, która otworzy wysłany link, zobaczy aktualne wyniki dla tych samych filtrów, a nie wyniki z chwili wysłania.

---

## Formularz

### Konflikt bez porównania wersji

Przy konflikcie `409` dane użytkownika zostają w formularzu, ale połączyć je z aktualną wersją trzeba ręcznie.
**Dalej:** podgląd „twoja wersja / aktualna wersja” przy każdym polu albo automatyczne łączenie zmian, które
dotyczą różnych pól.

### Brak historii zmian, usuwania produktów i informacji, kto zmienił

Aplikacja nie ma logowania, więc nie wie, kto zmienia produkt. **Dalej:** tabela historii zapisywana w tej samej
transakcji co produkt.

### Nieużywane wartości słownika zostają

Wartość dodana z formularza zostaje w słowniku, nawet jeśli użytkownik porzuci formularz. **Dalej:** okresowe
usuwanie nieużywanych wartości albo zatwierdzanie nowych przez moderatora.

### Numery produktów mają przerwy

Hibernate rezerwuje z bazy po 50 numerów naraz (`allocationSize`), żeby nie pytać o każdy osobno. Po restarcie
niewykorzystane numery przepadają. To skutek tej optymalizacji, a nie błąd.

---

## Zmiana masowa

### Jeden proces wykonujący operacje

Blokada `SKIP LOCKED` już teraz nie pozwala dwóm instancjom aplikacji wziąć tej samej operacji. Problem pojawi
się przy restarcie: aplikacja po starcie oznacza wszystkie operacje w toku (`RUNNING`) jako przerwane, także te,
które wykonuje inna, działająca instancja. **Dalej:** dzierżawa operacji. Instancja zapisuje, kto wykonuje
operację (`locked_by`), i regularnie potwierdza, że nadal działa (`heartbeat_at`). Za przerwaną uznaje się
dopiero operację bez takiego potwierdzenia.

### Przerwana operacja nie jest wznawiana ani cofana

Lista produktów i dotychczasowe wyniki zostają w bazie. **Dalej:** wznowienie to ponowne przetworzenie produktów
bez wyniku (`result IS NULL`). Cofnięcie wymagałoby zapisywania poprzednich wartości, a tego teraz nie ma.

### Nagłe zabicie procesu może zostawić produkty bez wyniku w raporcie

Wyniki zapisują się partiami po 500 produktów. Jeśli proces zostanie zabity bez ostrzeżenia (`kill -9`, awaria
serwera), do 499 produktów może być już zmienionych, ale bez wpisu w raporcie. Zwykłe zatrzymanie
(`docker compose stop` lub `restart`) zapisuje wyniki, co sprawdziłem ręcznie. **Dalej:** zapisywać wynik w tej
samej transakcji co produkt, kosztem jednego dodatkowego zapytania na produkt.

### Atrybut wielowartościowy: tylko zastąpienie

Nowa wartość zastępuje wszystkie dotychczasowe. **Dalej:** opcje „dodaj do istniejących” i „usuń wartość”.

### Raport pokazuje liczniki i 5 przykładów

Pełna lista wyników jest w tabeli `bulk_job_item`, ale nie da się jej pobrać z aplikacji. Stare operacje nie są
usuwane. **Dalej:** eksport raportu do CSV i okresowe sprzątanie.

### Ręczne zaznaczenie produktów znika po odświeżeniu strony

Zaznaczenie jest tylko w pamięci strony, w przeciwieństwie do filtrów zapisanych w adresie.

---

## Pozostałe

- **Frontend nie odróżnia ładowania danych od awarii backendu.** W obu przypadkach nginx zwraca błąd `502` lub
  `504`, a frontend pokazuje „Trwa ładowanie danych…”. **Dalej:** osobny endpoint z informacją o stanie aplikacji,
  sprawdzany np. przez Kubernetes (*readiness probe*).
- **Liczby są przesyłane jako tekst.** Kolumna `numeric(19,4)` ma większą precyzję niż liczby w JavaScripcie,
  więc tekst chroni przed zaokrągleniem.
- **PostgreSQL ma domyślne ustawienia** (`shared_buffers`, `work_mem`). Pomiary pokazały, że to wystarcza.
