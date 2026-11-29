# Feature Specification: Model danych katalogu i generator danych

**Feature Branch**: brak — praca na `main`, katalog `specs/001-data-model-and-generator`

**Created**: 2026-11-29

**Status**: Draft

**Input**: User description: "Model danych katalogu produktów i generator danych testowych. Drzewo
kategorii o dowolnej głębokości, atrybuty dziedziczone w dół drzewa, typy tekst/liczba/tak-nie/słownik,
wymagane i wielowartościowe; współdzielony słownik bez duplikatów; produkt z unikalnym EAN, jedną
kategorią-liściem, statusem DRAFT/ACTIVE i datą modyfikacji. Niezmiennik: ACTIVE ma komplet
wymaganych atrybutów (z odziedziczonymi). Kompletność per produkt. Generator przy pierwszym starcie:
200 000 produktów, ~500 kategorii do 6 poziomów, ~300 atrybutów, słownik 50 000 wartości, średnio
20 wartości na produkt, nierówny rozkład; nie uruchamia się ponownie; kilka minut. Poza zakresem:
edycja kategorii i definicji atrybutów, UI."

## Clarifications

### Session 2026-11-29

- Q: Czy ten sam atrybut może być przypisany do kategorii i do jej przodka jednocześnie? → A: Tak,
  ale tylko jako zaostrzenie: niżej w drzewie atrybut może stać się wymagany, nie może przestać
  nim być; atrybut jest wymagany, jeśli jest wymagany gdziekolwiek na ścieżce.
- Q: Czy system ma przyjmować żądania, zanim generator skończy ładować dane? → A: Nie; system
  zgłasza gotowość dopiero po załadowaniu danych, front pokazuje „Trwa ładowanie danych…”, postęp
  widać w logach.
- Q: Jakie formaty kodu EAN system ma akceptować? → A: Tylko EAN-13 (13 cyfr z cyfrą kontrolną);
  EAN-8/GTIN jako dalszy krok w README.
- Q: Jaką postać mają mieć wartości atrybutów liczbowych? → A: Liczba dziesiętna dokładna, do
  4 miejsc po przecinku, dodatnia lub ujemna.
- Q: Jaki odsetek produktów ma mieć status DRAFT i czy są wśród nich kompletne? → A: ~30% DRAFT;
  z nich ~80% niekompletnych i ~20% kompletnych (gotowych do aktywacji).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Pełne dane po pierwszym uruchomieniu (Priority: P1)

Osoba oceniająca rozwiązanie uruchamia system w pustym środowisku jednym poleceniem i po kilku
minutach ma katalog wypełniony danymi w docelowym wolumenie, bez żadnych ręcznych kroków.
Kolejne uruchomienia nie generują danych ponownie i nie niszczą zmian wprowadzonych w międzyczasie.

**Why this priority**: bez danych w pełnym wolumenie nie da się zbudować ani zweryfikować listy,
formularza i zmiany masowej, a wydajność na pełnych danych jest jawnym wymaganiem zadania.

**Independent Test**: uruchomienie systemu na pustym środowisku i sprawdzenie liczności oraz
rozkładu danych; ponowne uruchomienie i sprawdzenie, że liczności się nie zmieniły.

**Acceptance Scenarios**:

1. **Given** puste środowisko, **When** system zostaje uruchomiony, **Then** po zakończeniu
   ładowania katalog zawiera ok. 200 000 produktów, ~500 kategorii, ~300 atrybutów, słownik
   z ok. 50 000 wartości i średnio ok. 20 wartości atrybutów na produkt.
2. **Given** środowisko z wygenerowanymi danymi, **When** system zostaje uruchomiony ponownie,
   **Then** generator nie dodaje ani nie zmienia danych.
3. **Given** trwające ładowanie danych, **When** użytkownik otwiera aplikację, **Then** widzi
   komunikat „Trwa ładowanie danych…” zamiast niepełnych danych lub błędu, a system nie przyjmuje
   operacji na danych do zakończenia ładowania.
4. **Given** wygenerowane dane, **When** analizowany jest rozkład, **Then** jest on nierówny:
   drzewo ma gałęzie różnej głębokości (do 6 poziomów), niektóre wartości słownika (np. duże
   wydawnictwa) są używane wielokrotnie częściej niż pozostałe, a część produktów jest niekompletna.

---

### User Story 2 - Produkt aktywny jest zawsze kompletny (Priority: P1)

Zespół sklepu musi mieć pewność, że każdy produkt ze statusem ACTIVE ma uzupełnione wszystkie
atrybuty wymagane przez jego kategorię oraz wszystkie kategorie nadrzędne. Dla każdego produktu
znana jest kompletność w postaci „uzupełnione z wymaganych” (np. „7 z 9”).

**Why this priority**: to centralna reguła biznesowa zadania; każdy kolejny etap (formularz,
zmiana masowa) musi z niej korzystać, więc model musi ją wyrażać od początku.

**Independent Test**: sprawdzenie na całym zbiorze danych, że nie istnieje produkt ACTIVE
z brakującym wymaganym atrybutem, oraz że kompletność każdego produktu zgadza się z faktycznie
uzupełnionymi wartościami; próba zapisania niekompletnego produktu jako ACTIVE kończy się odmową.

**Acceptance Scenarios**:

1. **Given** kategoria-liść z 2 wymaganymi atrybutami i rodzic z 1 wymaganym atrybutem,
   **When** produkt w tym liściu ma uzupełnione 2 z 3, **Then** jego kompletność to „2 z 3”
   i nie może mieć statusu ACTIVE.
2. **Given** wymagany atrybut tak/nie z wartością „nie”, **When** liczona jest kompletność,
   **Then** atrybut jest uzupełniony.
3. **Given** wymagany atrybut liczbowy z wartością 0, **When** liczona jest kompletność,
   **Then** atrybut jest uzupełniony.
4. **Given** wymagany atrybut tekstowy z wartością pustą albo z samych spacji, **When** liczona
   jest kompletność, **Then** atrybut nie jest uzupełniony.
5. **Given** wymagany atrybut wielowartościowy bez żadnej wartości, **When** liczona jest
   kompletność, **Then** atrybut nie jest uzupełniony.
6. **Given** produkt DRAFT z kompletem wymaganych atrybutów, **When** zostaje przełączony na
   ACTIVE, **Then** zmiana się udaje; **Given** produkt bez kompletu, **When** próbuje się go
   przełączyć na ACTIVE, **Then** zmiana zostaje odrzucona ze wskazaniem brakujących atrybutów.

---

### User Story 3 - Atrybuty dziedziczone w drzewie kategorii (Priority: P2)

Zespół sklepu definiuje atrybut raz, na odpowiednio wysokim poziomie drzewa (np. „Autor” na
„Książkach”), i obowiązuje on wszystkie produkty w tej kategorii i we wszystkich jej
podkategoriach. Produkty są przypisywane wyłącznie do kategorii-liści.

**Why this priority**: dziedziczenie określa, jakie atrybuty ma produkt, a więc i kompletność;
bez niego niezmiennik z US2 nie jest dobrze zdefiniowany.

**Independent Test**: dla wybranej kategorii-liścia zestaw jej atrybutów jest sumą atrybutów
zdefiniowanych na niej i na wszystkich jej przodkach; żaden produkt nie jest przypisany do
kategorii mającej podkategorie.

**Acceptance Scenarios**:

1. **Given** drzewo „Książki > Literatura > Kryminał” z atrybutem „Autor” na „Książkach”
   i „Seria” na „Kryminale”, **When** sprawdzane są atrybuty produktu w „Kryminale”,
   **Then** obejmują one „Autor” i „Seria”.
2. **Given** kategoria mająca podkategorie, **When** próbuje się przypisać do niej produkt,
   **Then** przypisanie zostaje odrzucone.
3. **Given** atrybut „Autor” opcjonalny na „Książkach” i wymagany na „Kryminale”, **When**
   sprawdzane są atrybuty produktu w „Kryminale”, **Then** „Autor” występuje raz i jest wymagany;
   dla produktu w innym liściu „Książek” pozostaje opcjonalny.
4. **Given** wygenerowane drzewo, **When** sprawdzana jest jego głębokość, **Then** istnieją
   gałęzie o różnej długości, a najgłębsza ma 6 poziomów; model nie ogranicza liczby poziomów.

---

### User Story 4 - Słownik bez duplikatów (Priority: P2)

Słownik to lista dozwolonych wartości, z której korzysta jeden lub więcej atrybutów (np. lista
wydawnictw dla „Wydawnictwa” książek i „Wydawcy” gier). Słownik nie zawiera duplikatów — wartości
różniące się tylko wielkością liter lub spacjami są tą samą wartością.

**Why this priority**: duplikaty w słowniku psują filtrowanie („wszystkie produkty wydawnictwa X”)
i zmianę masową; reguła musi być w modelu, zanim formularz pozwoli dodawać wartości.

**Independent Test**: próba dodania do słownika wartości różniącej się od istniejącej tylko
wielkością liter lub spacjami nie tworzy nowej pozycji; w wygenerowanych danych nie ma duplikatów.

**Acceptance Scenarios**:

1. **Given** słownik z wartością „Wydawnictwo Znak”, **When** dodawana jest wartość
   „  wydawnictwo   ZNAK ”, **Then** nie powstaje nowa pozycja, a wskazywana jest istniejąca.
2. **Given** dwa atrybuty korzystające z tego samego słownika, **When** do słownika zostaje dodana
   wartość, **Then** jest ona dostępna dla obu atrybutów.
3. **Given** dwie równoczesne próby dodania tej samej (po normalizacji) wartości, **When** obie
   się kończą, **Then** w słowniku istnieje dokładnie jedna taka pozycja.

---

### User Story 5 - Poprawny i unikalny EAN (Priority: P3)

Każdy produkt ma kod EAN, który jest unikalny w katalogu i ma poprawną cyfrę kontrolną. Kod
zachowuje zera wiodące.

**Why this priority**: EAN identyfikuje produkt biznesowo i jest kluczem wyszukiwania, ale reguła
jest prosta i niezależna od pozostałych.

**Independent Test**: w wygenerowanych danych wszystkie EAN-y są unikalne i mają poprawną cyfrę
kontrolną; próba zapisania produktu z błędną cyfrą kontrolną lub z istniejącym EAN-em jest
odrzucana.

**Acceptance Scenarios**:

1. **Given** EAN z błędną cyfrą kontrolną, **When** zapisywany jest produkt, **Then** zapis jest
   odrzucony z informacją o niepoprawnym EAN.
2. **Given** istniejący produkt z danym EAN, **When** zapisywany jest inny produkt z tym samym
   EAN, **Then** zapis jest odrzucony.
3. **Given** EAN zaczynający się od zera, **When** produkt jest zapisany i odczytany, **Then** EAN
   jest identyczny, z zerami wiodącymi.

---

### Edge Cases

- Kategoria (wraz z przodkami) bez żadnych wymaganych atrybutów: kompletność „0 z 0”, produkt może
  być ACTIVE.
- Wymagany atrybut wielowartościowy z listą zawierającą wyłącznie puste teksty lub same spacje:
  nie jest uzupełniony.
- Ta sama wartość podana dwukrotnie w atrybucie wielowartościowym jednego produktu: zapisywana jest
  raz.
- Wartość atrybutu słownikowego spoza słownika przypisanego do atrybutu: zapis odrzucony.
- Wartość niezgodna z typem atrybutu (np. tekst w atrybucie liczbowym): zapis odrzucony.
- Wartość atrybutu, którego nie ma w kategorii produktu ani u jej przodków: zapis odrzucony.
- Ładowanie danych przerwane w połowie (np. wyłączenie systemu): częściowe dane nie zostają
  zachowane, a następne uruchomienie automatycznie ładuje dane od nowa.
- Liczby z częścią ułamkową (do 4 miejsc) i ujemne są poprawnymi wartościami atrybutu liczbowego;
  wartość z 5 lub więcej miejscami po przecinku jest odrzucana.

## Requirements *(mandatory)*

### Functional Requirements

**Kategorie i atrybuty**

- **FR-001**: System MUST przechowywać kategorie jako drzewo o dowolnej głębokości, w którym każda
  kategoria poza korzeniami ma dokładnie jednego rodzica.
- **FR-002**: System MUST udostępniać dla każdej kategorii jej pełną ścieżkę do wyświetlenia
  (np. „Książki > Literatura > Kryminał”).
- **FR-003**: System MUST pozwalać przypisać atrybut do kategorii jako wymagany lub opcjonalny;
  atrybut obowiązuje produkty tej kategorii i wszystkich jej podkategorii.
- **FR-004**: Atrybut MUST mieć unikalny kod, nazwę, typ (tekst, liczba, tak/nie, wartość ze
  słownika) i informację, czy jest wielowartościowy; atrybut słownikowy MUST wskazywać słownik.
- **FR-005**: System MUST wyznaczać zestaw atrybutów produktu jako sumę atrybutów jego kategorii
  i wszystkich jej przodków, wraz z informacją, które są wymagane. Atrybut przypisany na kilku
  poziomach ścieżki występuje w zestawie raz i jest wymagany, jeśli jest wymagany na którymkolwiek
  z nich.
- **FR-005a**: System MUST odrzucać przypisanie atrybutu jako opcjonalnego w kategorii, której
  przodek ma ten atrybut jako wymagany (redefinicja może tylko zaostrzać wymaganie).

**Słownik**

- **FR-006**: Słownik MUST być osobną listą wartości, z której może korzystać wiele atrybutów.
- **FR-007**: System MUST zapobiegać duplikatom w słowniku: wartości równe po normalizacji
  (usunięcie spacji z brzegów, zwinięcie wielokrotnych spacji, ujednolicenie wielkości liter
  i zapisu znaków Unicode) są tą samą wartością — również przy równoczesnym dodawaniu.
- **FR-008**: System MUST zachowywać wartość słownika w postaci podanej przy pierwszym dodaniu
  (do wyświetlania), niezależnie od postaci znormalizowanej.

**Produkt**

- **FR-009**: Produkt MUST mieć EAN, nazwę, dokładnie jedną kategorię, status (DRAFT lub ACTIVE)
  i datę ostatniej modyfikacji.
- **FR-010**: System MUST akceptować wyłącznie EAN-13 (dokładnie 13 cyfr) i odrzucać kody o innej
  długości, ze znakami innymi niż cyfry, z niepoprawną cyfrą kontrolną oraz EAN już używany przez
  inny produkt; EAN MUST być przechowywany z zerami wiodącymi.
- **FR-011**: System MUST pozwalać przypisać produkt wyłącznie do kategorii-liścia.
- **FR-012**: System MUST przechowywać wartości atrybutów produktu zgodnie z typem atrybutu;
  atrybut wielowartościowy MAY mieć wiele wartości, jednowartościowy — co najwyżej jedną.
- **FR-012a**: Wartość atrybutu liczbowego MUST być liczbą dziesiętną przechowywaną dokładnie (bez
  zaokrągleń binarnych), z co najwyżej 4 miejscami po przecinku, dodatnią lub ujemną; wartości
  z większą liczbą miejsc po przecinku MUST być odrzucane, a nie zaokrąglane.
- **FR-013**: System MUST odrzucać wartości niezgodne z typem, spoza słownika atrybutu oraz wartości
  atrybutów nienależących do kategorii produktu (z przodkami).

**Niezmiennik i kompletność**

- **FR-014**: Atrybut MUST być uznany za uzupełniony, gdy ma co najmniej jedną wartość niepustą:
  wartość tak/nie (również „nie”), liczba (również 0), tekst zawierający znak inny niż biały,
  pozycja słownika. Pusty tekst, tekst z samych białych znaków, brak wartości i pusta lista nie
  są uzupełnione.
- **FR-015**: System MUST odrzucić każdą zmianę, po której produkt ACTIVE nie miałby uzupełnionych
  wszystkich wymaganych atrybutów (z odziedziczonymi), wskazując brakujące atrybuty.
- **FR-016**: Reguła z FR-015 MUST być sprawdzana w jednym miejscu, wspólnym dla wszystkich ścieżek
  zmiany produktu (obecnych i przyszłych: formularz, zmiana kategorii, zmiana masowa), w ramach
  tej samej operacji co zapis.
- **FR-017**: System MUST znać dla każdego produktu kompletność (liczba uzupełnionych wymaganych /
  liczba wymaganych) bez przeliczania jej przy każdym odczycie listy; kompletność MUST być
  aktualizowana przy każdej zmianie wartości atrybutów lub kategorii produktu.
- **FR-018**: Każda zmiana wartości atrybutów produktu MUST aktualizować datę ostatniej modyfikacji
  produktu i być wykrywalna jako zmiana produktu (podstawa ochrony przed konfliktem równoczesnej
  edycji w kolejnych etapach).

**Generator danych**

- **FR-019**: System MUST przy pierwszym uruchomieniu w pustym środowisku automatycznie załadować
  dane: ok. 200 000 produktów, ~500 kategorii w drzewie do 6 poziomów, ~300 atrybutów, słownik(i)
  z łącznie ok. 50 000 wartości, średnio ok. 20 wartości atrybutów na produkt (~4 mln wartości).
- **FR-020**: Generator MUST NOT uruchamiać się ponownie, gdy dane zostały już załadowane w całości.
- **FR-020a**: System MUST zgłaszać gotowość do obsługi żądań dopiero po zakończeniu ładowania
  danych; w trakcie ładowania MUST raportować postęp (np. etap i liczbę załadowanych rekordów),
  a interfejs MUST informować użytkownika, że trwa ładowanie.
- **FR-021**: Generator MUST tworzyć nierówny, realistyczny rozkład: drzewo o różnej szerokości
  i głębokości gałęzi, wartości słownika o bardzo zróżnicowanej popularności, produkty wyłącznie
  w liściach, różna liczba produktów w kategoriach, ok. 30% produktów w statusie DRAFT (w większości
  niekompletnych, ok. 20% z nich kompletnych i gotowych do aktywacji).
- **FR-022**: Wszystkie wygenerowane produkty ACTIVE MUST spełniać niezmiennik z FR-015; wszystkie
  wygenerowane EAN-y MUST być unikalne i poprawne; słownik MUST być bez duplikatów; kompletność
  wygenerowanych produktów MUST zgadzać się z ich wartościami.
- **FR-023**: Generator MUST wygenerować dane, które pozwolą przetestować kolejne etapy: atrybuty
  wszystkich typów, atrybuty wielowartościowe, atrybuty słownikowe współdzielące słownik, atrybuty
  opcjonalne wyżej i wymagane niżej w drzewie, produkty ACTIVE i DRAFT w większości kategorii.

### Key Entities

- **Kategoria**: węzeł drzewa; ma nazwę, rodzica (poza korzeniami) i pełną ścieżkę do
  wyświetlania. Kategoria-liść to kategoria bez podkategorii.
- **Atrybut**: definicja cechy produktu; kod (unikalny), nazwa, typ, wielowartościowość; atrybut
  słownikowy wskazuje słownik.
- **Przypisanie atrybutu do kategorii**: łączy atrybut z kategorią i określa, czy jest wymagany;
  obowiązuje kategorię i jej poddrzewo.
- **Słownik**: nazwana lista dozwolonych wartości współdzielona przez atrybuty.
- **Wartość słownika**: pozycja słownika; postać do wyświetlania i postać znormalizowana unikalna
  w obrębie słownika.
- **Produkt**: EAN, nazwa, kategoria-liść, status, data modyfikacji, kompletność (uzupełnione /
  wymagane), znacznik wersji zmiany.
- **Wartość atrybutu produktu**: pojedyncza wartość atrybutu dla produktu (tekst, liczba, tak/nie
  albo wskazanie wartości słownika); atrybut wielowartościowy ma wiele takich wartości.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Od uruchomienia systemu w pustym środowisku do pełnych danych mija nie więcej niż
  5 minut na typowym komputerze deweloperskim.
- **SC-002**: Ponowne uruchomienie z istniejącymi danymi nie zmienia liczności żadnego rodzaju
  danych (0 nowych i 0 zmienionych rekordów).
- **SC-003**: Liczności wygenerowanych danych mieszczą się w ±10% wartości docelowych
  (200 000 produktów, 500 kategorii, 300 atrybutów, 50 000 wartości słownika, 4 mln wartości
  atrybutów).
- **SC-004**: Sprawdzenie całego zbioru danych wykazuje 0 produktów ACTIVE z brakującym wymaganym
  atrybutem, 0 produktów z niezgodną kompletnością, 0 duplikatów w słowniku, 0 niepoprawnych lub
  powtórzonych EAN-ów i 0 produktów poza kategoriami-liśćmi.
- **SC-005**: Rozkład jest nierówny: najpopularniejsze 1% wartości słownika odpowiada za co najmniej
  30% ich użyć; 25–35% produktów ma status DRAFT, a 70–90% z nich jest niekompletnych (reszta ma
  komplet wymaganych atrybutów); drzewo ma gałęzie co najmniej trzech
  różnych głębokości, a najgłębsza ma 6 poziomów.
- **SC-006**: Każda reguła z US2–US5 ma przypadek testowy, który potwierdza odrzucenie niepoprawnej
  zmiany (niekompletny ACTIVE, kategoria nie-liść, duplikat słownika, w tym równoczesny, błędny
  lub powtórzony EAN).

## Assumptions

- Edycja drzewa kategorii, atrybutów i przypisań atrybutów do kategorii jest poza zakresem; te dane
  powstają wyłącznie w generatorze. Dlatego nie występuje sytuacja „nowy wymagany atrybut
  w kategorii z aktywnymi produktami” (opis w README).
- EAN-8 i inne formaty GTIN są poza zakresem (opis w README jako dalszy krok).
- Tekst atrybutu ma rozsądny limit długości (np. do 1000 znaków), a nazwa produktu do 255 znaków.
- Normalizacja wartości słownika nie usuwa polskich znaków diakrytycznych („Łódź” ≠ „Lodz”).
- Ładowanie danych jest jednorazowe i niepodzielne: przerwane ładowanie jest w całości wycofywane
  i powtarzane od początku przy następnym starcie; wznawianie od miejsca przerwania jest poza zakresem.
- Zmiana logiki generatora w trakcie pracy wymaga wyczyszczenia środowiska (dane wygenerowane
  wcześniej nie są przeliczane).
- Cel czasu ładowania (SC-001) dotyczy komputera deweloperskiego z bazą w kontenerze; nie jest to
  wymaganie produkcyjne.
- Dane generowane są bez sensu biznesowego (losowe nazwy), ale z realistycznym rozkładem.
- Brak logowania i uprawnień — każdy użytkownik systemu ma pełny dostęp.
