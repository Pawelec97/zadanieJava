# Feature Specification: Lista produktów

**Feature Branch**: brak — praca na `main`, katalog `specs/002-product-list`

**Created**: 2026-11-29

**Status**: Draft

**Input**: User description: "Lista produktów w panelu sklepu (200 000 produktów z 001): kolumny nazwa,
EAN, pełna ścieżka kategorii, status, kompletność, data modyfikacji. Wyszukiwanie po fragmencie nazwy
lub EAN; kategoria z podkategoriami; status; wartość wybranego atrybutu słownikowego (z podpowiadaniem
z dużego słownika); sortowanie po nazwie i dacie modyfikacji; stronicowanie z numerami stron i łączną
liczbą wyników; filtry łączone (AND). Stan widoku w linku — przetrwa odświeżenie, można go wysłać;
łagodny fallback dla złych parametrów. Stabilna kolejność. Sprawne działanie na pełnym wolumenie,
dla szerokich i rzadkich filtrów. Poza zakresem: zaznaczanie i zmiana masowa, edycja, eksport."

## Clarifications

### Session 2026-11-29

- Q: Jak ma działać wyszukiwanie po nazwie? → A: Fragment w dowolnym miejscu nazwy (także w środku
  słowa), bez względu na wielkość liter, minimum 3 znaki.
- Q: Czy wyszukiwanie po EAN-ie działa też na części kodu? → A: Pełne 13 cyfr — dopasowanie dokładne;
  7–12 cyfr — prefiks EAN-u; krótsze ciągi cyfr — jak fragment nazwy.
- Q: Ile filtrów po wartości słownikowej naraz? → A: Jedna para (atrybut, wartość); wiele par —
  dalszy krok w README.
- Q: Czy łączna liczba wyników ma być zawsze dokładna? → A: Tak, zawsze dokładna; koszt mierzony na
  pełnych danych, wariant przybliżony opisany w README.
- Q: Jak sortować po nazwie? → A: Domyślnym porządkiem bazy; dokładny porządek polskiego alfabetu
  (kolacja ICU `pl`) jako dalszy krok w README.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Przeglądanie katalogu stronami (Priority: P1)

Pracownik sklepu otwiera listę produktów i widzi tabelę z nazwą, EAN-em, pełną ścieżką kategorii,
statusem, kompletnością („7/9”) i datą ostatniej modyfikacji. Widzi łączną liczbę wyników i przechodzi
między stronami po numerach.

**Why this priority**: to podstawowy widok panelu; każdy filtr i sortowanie działa na tej tabeli.

**Independent Test**: otwarcie listy bez filtrów pokazuje pierwszą stronę z kompletem kolumn
i łączną liczbę 200 000; przejście na stronę 3 pokazuje kolejne wyniki bez powtórzeń.

**Acceptance Scenarios**:

1. **Given** katalog z danymi, **When** użytkownik otwiera listę, **Then** widzi pierwszą stronę
   posortowaną od ostatnio zmodyfikowanych, wszystkie kolumny i łączną liczbę wyników.
2. **Given** pierwsza strona, **When** użytkownik przechodzi na stronę 3, **Then** widzi kolejne
   produkty, a żaden produkt z poprzednich stron się nie powtarza.
3. **Given** produkt z kompletnością 7 z 9, **When** jest na liście, **Then** kolumna kompletności
   pokazuje „7/9”.

---

### User Story 2 - Wyszukiwanie po nazwie lub EAN (Priority: P1)

Pracownik wpisuje fragment nazwy („harry”) albo kod EAN i dostaje pasujące produkty.

**Why this priority**: najczęstszy sposób dotarcia do konkretnego produktu.

**Independent Test**: wyszukanie fragmentu nazwy zwraca tylko produkty, których nazwa go zawiera
(bez względu na wielkość liter); wyszukanie pełnego EAN-u zwraca dokładnie ten produkt.

**Acceptance Scenarios**:

1. **Given** produkty „Harry i kamień” i „Kamień milowy”, **When** użytkownik szuka „kamień”,
   **Then** widzi oba; **When** szuka „HARRY”, **Then** widzi tylko pierwszy; **When** szuka „amie”
   (fragment w środku słowa), **Then** widzi oba.
2. **Given** produkt z EAN 5901234123457, **When** użytkownik wpisuje ten kod, **Then** widzi
   dokładnie ten produkt.
3. **Given** produkty z EAN-ami zaczynającymi się od 5901234, **When** użytkownik wpisuje „5901234”,
   **Then** widzi wszystkie produkty z tym prefiksem i tylko je.
4. **Given** fraza krótsza niż minimalna długość, **When** użytkownik ją wpisuje, **Then** widzi
   podpowiedź o minimalnej długości frazy zamiast nieczytelnych lub wolnych wyników.

---

### User Story 3 - Zawężenie do kategorii i statusu (Priority: P1)

Pracownik wybiera kategorię z drzewa i widzi produkty z niej oraz ze wszystkich jej podkategorii;
może dodatkowo zawęzić do DRAFT albo ACTIVE.

**Why this priority**: praca w panelu odbywa się zwykle w obrębie działu (kategorii) i statusu
(np. „co jeszcze nie jest aktywne w Kryminałach”).

**Independent Test**: wybór kategorii głównej zwraca produkty z całego jej poddrzewa; dodanie
statusu DRAFT zawęża wynik do produktów DRAFT z tego poddrzewa.

**Acceptance Scenarios**:

1. **Given** drzewo „Książki > Literatura > Kryminał”, **When** użytkownik wybiera „Literatura”,
   **Then** widzi produkty z „Kryminału” i innych podkategorii „Literatury”, a nie widzi produktów
   spoza niej.
2. **Given** wybrana kategoria, **When** użytkownik dodaje filtr statusu DRAFT, **Then** widzi tylko
   produkty DRAFT z tej kategorii i jej podkategorii.

---

### User Story 4 - Filtr po wartości atrybutu słownikowego (Priority: P2)

Pracownik wybiera atrybut słownikowy (np. „Wydawnictwo”), zaczyna wpisywać nazwę wartości, wybiera
ją z podpowiedzi i widzi wszystkie produkty z tą wartością.

**Why this priority**: wprost wymagane („wszystkie produkty wydawnictwa X”) i podstawa zmiany masowej
w specu 004; wymaga podpowiadania z dużego słownika (dziesiątki tysięcy pozycji).

**Independent Test**: wybór atrybutu i wartości zwraca tylko produkty, które mają tę wartość w tym
atrybucie; podpowiedzi pojawiają się po kilku znakach i nie zawierają wartości spoza słownika atrybutu.

**Acceptance Scenarios**:

1. **Given** atrybut „Wydawnictwo” i słownik z 25 000 wartości, **When** użytkownik wpisuje „zna”,
   **Then** widzi ograniczoną liczbę podpowiedzi zawierających „zna”.
2. **Given** wybrana wartość „Znak”, **When** lista się odświeża, **Then** widzi wyłącznie produkty
   z „Znak” w atrybucie „Wydawnictwo” (atrybut wielowartościowy: wystarczy jedna z wartości).
3. **Given** filtr wartości i filtr kategorii, **When** oba są aktywne, **Then** wynik spełnia oba.

---

### User Story 5 - Sortowanie (Priority: P2)

Pracownik sortuje listę po nazwie albo po dacie modyfikacji, rosnąco lub malejąco.

**Why this priority**: porządkuje wyniki filtrów; wymagane wprost.

**Independent Test**: zmiana sortowania zmienia kolejność zgodnie z wybraną kolumną i kierunkiem;
produkty o tej samej nazwie lub dacie zawsze w tej samej kolejności.

**Acceptance Scenarios**:

1. **Given** lista, **When** użytkownik sortuje po nazwie rosnąco, **Then** produkty są w kolejności
   alfabetycznej nazw.
2. **Given** kilka produktów o identycznej nazwie, **When** lista jest sortowana po nazwie
   i stronicowana, **Then** ich kolejność jest zawsze taka sama i żaden nie pojawia się na dwóch
   stronach ani nie znika.

---

### User Story 6 - Widok w linku (Priority: P1)

Pracownik ustawia filtry, sortowanie i stronę, odświeża przeglądarkę albo wysyła link koledze —
w obu przypadkach otwiera się ten sam widok.

**Why this priority**: wymagane wprost; bez tego każdy filtr trzeba ustawiać od nowa, a współpraca
w zespole jest utrudniona.

**Independent Test**: skopiowanie adresu z ustawionymi filtrami do nowej karty pokazuje identyczny
widok (filtry, sortowanie, strona, wyniki).

**Acceptance Scenarios**:

1. **Given** ustawione: fraza, kategoria, status, wartość słownika, sortowanie i strona 2, **When**
   użytkownik odświeża stronę, **Then** widzi ten sam widok z tymi samymi ustawieniami.
2. **Given** link z widokiem, **When** kolega otwiera go w swojej przeglądarce, **Then** widzi ten sam
   widok.
3. **Given** link z nieistniejącą kategorią, nieznanym sortowaniem lub stroną poza zakresem, **When**
   ktoś go otwiera, **Then** widzi listę z pominięciem błędnego parametru (lub ostatnią istniejącą
   stronę) i krótką informację, zamiast strony błędu.
4. **Given** użytkownik wpisuje frazę wyszukiwania, **When** pisze kolejne znaki, **Then** historia
   przeglądarki nie zapełnia się wpisem na każdy znak, a „wstecz” wraca do poprzedniego widoku.

---

### Edge Cases

- Brak wyników: lista pokazuje komunikat „Brak produktów spełniających filtry” i liczbę 0, a nie pustą
  tabelę bez wyjaśnienia.
- Zmiana filtra lub sortowania przy stronie > 1: wracamy na stronę 1.
- Fraza wyszukiwania z samych spacji: traktowana jak brak frazy.
- Fraza z samych cyfr: 13 → EAN dokładnie, 7–12 → prefiks EAN-u, 3–6 → fragment nazwy (FR-005);
  więcej niż 13 cyfr → brak wyników z informacją, że EAN ma 13 cyfr.
- Filtr po atrybucie słownikowym bez wybranej wartości: nie zawęża listy.
- Wartość słownika z linku, która nie należy do słownika wybranego atrybutu: pomijana z informacją.
- Strona bardzo daleka (np. 3 000): wynik jest poprawny, czas odpowiedzi może być dłuższy (patrz SC).
- Produkt zmieniony w trakcie przeglądania: po przejściu na kolejną stronę może zmienić pozycję —
  akceptowalne (brak „zamrożonego” widoku).

## Requirements *(mandatory)*

### Functional Requirements

**Tabela i stronicowanie**

- **FR-001**: Lista MUST pokazywać dla każdego produktu: nazwę, EAN, pełną ścieżkę kategorii, status,
  kompletność jako „uzupełnione/wymagane” i datę ostatniej modyfikacji.
- **FR-002**: Lista MUST być stronicowana z numerami stron (w tym ostatnią) i pokazywać dokładną
  łączną liczbę wyników dla bieżących filtrów; rozmiar strony do wyboru z kilku wartości (domyślnie 50).
- **FR-003**: Domyślna kolejność MUST być od ostatnio zmodyfikowanych.

**Wyszukiwanie i filtry**

- **FR-004**: System MUST wyszukiwać produkty, których nazwa zawiera podaną frazę w dowolnym miejscu
  (także w środku słowa: „otter” → „Harry Potter”), bez względu na wielkość liter; fraza MUST mieć
  co najmniej 3 znaki (krótsza → podpowiedź, brak filtrowania).
- **FR-005**: Fraza złożona z samych cyfr MUST być interpretowana po długości: 13 cyfr → produkt
  o dokładnie tym EAN-ie; 7–12 cyfr → produkty, których EAN zaczyna się od tych cyfr (np. prefiks
  producenta); mniej niż 7 cyfr → wyszukiwanie jak fragmentu nazwy (FR-004).
- **FR-006**: System MUST filtrować po kategorii z uwzględnieniem wszystkich jej podkategorii.
- **FR-007**: System MUST filtrować po statusie (DRAFT, ACTIVE lub oba).
- **FR-008**: System MUST filtrować po wartości wybranego atrybutu słownikowego — jedna para (atrybut,
  wartość) naraz; produkt pasuje, gdy ma tę wartość w tym atrybucie (w atrybucie wielowartościowym —
  jako jedną z wartości). Wybór innej pary zastępuje poprzednią.
- **FR-009**: System MUST podpowiadać wartości słownika atrybutu po wpisaniu fragmentu (co najmniej
  2 znaki), zwracając ograniczoną liczbę dopasowań (do 20), najpierw zaczynające się od frazy.
- **FR-010**: Wszystkie aktywne filtry MUST być łączone koniunkcją (AND).

**Sortowanie i stabilność**

- **FR-011**: System MUST sortować po nazwie albo dacie modyfikacji, rosnąco albo malejąco.
- **FR-012**: Kolejność MUST być całkowita i stabilna: przy równych wartościach sortowania o kolejności
  rozstrzyga niezmienny identyfikator produktu, więc te same dane dają zawsze tę samą kolejność.

**Stan widoku**

- **FR-013**: Fraza, kategoria, status, atrybut i wartość słownika, sortowanie, kierunek, strona
  i rozmiar strony MUST być zapisane w adresie strony; otwarcie adresu odtwarza widok.
- **FR-014**: Nieprawidłowe lub nieaktualne parametry adresu MUST być pomijane (lub zastępowane
  najbliższą poprawną wartością, np. ostatnią stroną) z krótką informacją dla użytkownika.
- **FR-015**: Wpisywanie frazy MUST nie tworzyć wpisu w historii przeglądarki na każdy znak, a wyniki
  MUST odświeżać się po krótkiej przerwie w pisaniu, nie po każdym znaku.
- **FR-016**: Zmiana dowolnego filtra lub sortowania MUST przywracać stronę 1.

**Wydajność**

- **FR-017**: Lista MUST działać na pełnym wolumenie (200 000 produktów, ~4 mln wartości atrybutów)
  dla filtrów szerokich (cała kategoria główna, najpopularniejsza wartość słownika) i wąskich (rzadka
  wartość słownika, rzadka fraza), w czasach z SC-001–SC-003.

### Key Entities

- **Wiersz listy**: widok produktu do przeglądania — nazwa, EAN, pełna ścieżka kategorii, status,
  kompletność, data modyfikacji (dane z modelu ze specu 001, bez wartości atrybutów).
- **Kryteria listy**: fraza, kategoria, status, para (atrybut słownikowy, wartość), sortowanie,
  kierunek, strona, rozmiar strony — zapisywane w adresie widoku.
- **Podpowiedź wartości słownika**: identyfikator i postać do wyświetlania wartości słownika atrybutu.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Na pełnych danych pierwsza strona wyników (razem z łączną liczbą) pojawia się w czasie
  ≤ 1 s dla każdego z przypadków: brak filtrów; cała kategoria główna; najpopularniejsza wartość
  słownika; rzadka wartość słownika; fraza nazwy; EAN; kombinacja kategorii, statusu i wartości.
- **SC-002**: Podpowiedzi wartości słownika pojawiają się w ≤ 300 ms od przerwy w pisaniu, dla
  słownika z 25 000 wartości.
- **SC-003**: Strona 100 dowolnego z przypadków SC-001 ładuje się w ≤ 2 s; dalsze strony mogą być
  wolniejsze (opisane w dokumentacji).
- **SC-004**: Dla każdego przypadku z SC-001 przejście przez kolejne strony nie powtarza i nie gubi
  żadnego produktu (przy niezmiennych danych).
- **SC-005**: Otwarcie skopiowanego adresu w nowej karcie odtwarza widok w 100% przypadków
  testowych (wszystkie kombinacje parametrów z FR-013).
- **SC-006**: Pomiary czasów z SC-001 i SC-003 są udokumentowane wraz z planem wykonania zapytań
  na pełnych danych.

## Assumptions

- Dane i model pochodzą ze specu 001; lista tylko czyta (bez edycji, zaznaczania i zmiany masowej).
- Wyszukiwanie po nazwie rozróżnia polskie znaki („łódź” nie znajdzie „lodz”); nie obejmuje odmiany
  słów ani literówek (to zakres wyszukiwarki pełnotekstowej — opis w README).
- Sortowanie po nazwie używa domyślnego porządku bazy (polskie litery w pobliżu liter bazowych, ale
  nie dokładnie wg polskiej normy); dokładny porządek (np. „Ł” zawsze po „L”) — dalszy krok w README.
- Przy znacznie większym wolumenie dokładny licznik można zastąpić szacowanym lub uciętym
  („ponad 10 000”) — opis w README.
- Dostępne rozmiary strony: 25, 50, 100.
- Drzewo kategorii do wyboru filtra jest w całości dostępne w interfejsie (~500 pozycji).
- Filtr słownikowy z wieloma parami lub wieloma wartościami jednego atrybutu — dalszy krok w README.
- Brak logowania i uprawnień.
