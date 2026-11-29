# Feature Specification: Formularz produktu

**Feature Branch**: brak — praca na `main`, katalog `specs/003-product-form`

**Created**: 2026-11-29

**Status**: Draft

**Input**: User description: "Formularz tworzenia i edycji produktu: pola stałe (EAN, nazwa, kategoria-liść,
status) i pola atrybutów budowane dynamicznie z atrybutów kategorii (z odziedziczonymi) wg typów,
wielowartościowe, wymagane oznaczone, kompletność na żywo. Dodawanie brakującej wartości słownika z formularza
bez duplikatów. System źródłem prawdy walidacji, błędy przy polach; ACTIVE wymaga kompletu. Zmiana kategorii:
wartości spoza nowej kategorii usuwane przy zapisie, podgląd przed zapisem (decyzja 4); ACTIVE po zmianie
kategorii — komplet w tym samym zapisie albo odmowa, możliwe świadome przejście na DRAFT (decyzja 5).
Równoczesna edycja: zapis po cudzej zmianie odrzucony czytelnie, wpisane dane nie przepadają. Poza zakresem:
usuwanie, historia zmian, edycja definicji, zmiana masowa."

## Clarifications

### Session 2026-11-29

- Q: Co po odrzuceniu zapisu z powodu cudzej zmiany? → A: Komunikat o konflikcie, wpisane dane zostają
  w polach, przycisk „Wczytaj aktualną wersję” (po potwierdzeniu utraty zmian); bez podglądu różnic,
  automatycznego scalania i „nadpisz mimo to” (opis w README jako dalszy krok).
- Q: Kiedy wartość dodana z formularza trafia do słownika? → A: Od razu po „Dodaj” — jest wybrana w polu
  i zostaje w słowniku nawet przy porzuceniu formularza (sprzątanie nieużywanych wartości — README).
- Q: Co sprawdza sam formularz przed wysłaniem? → A: Format i wymagane (liczba ≤ 4 miejsca, długości,
  EAN-13 z cyfrą kontrolną, komplet przy ACTIVE) — z takimi błędami zapis nie jest wysyłany; duplikat EAN,
  konflikt wersji i przynależność do słownika — tylko system.
- Q: Gdzie trafia użytkownik po udanym zapisie? → A: Zostaje w formularzu z potwierdzeniem „Zapisano”;
  nowy produkt przechodzi pod adres swojej edycji (odświeżenie nie tworzy duplikatu).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Edycja produktu z atrybutami kategorii (Priority: P1)

Pracownik klika produkt na liście i widzi formularz: EAN, nazwę, kategorię, status oraz pola wszystkich
atrybutów obowiązujących w kategorii (także odziedziczonych), każde w postaci odpowiedniej do typu, z
oznaczeniem wymaganych i bieżącą kompletnością. Poprawia wartości i zapisuje.

**Why this priority**: to główny sposób uzupełniania danych produktu i doprowadzania go do statusu ACTIVE.

**Independent Test**: otwarcie istniejącego produktu pokazuje jego aktualne wartości w polach właściwych typów;
zmiana wartości i zapis aktualizują produkt, a na liście zmienia się data modyfikacji i kompletność.

**Acceptance Scenarios**:

1. **Given** produkt w kategorii z 9 wymaganymi atrybutami (część odziedziczona), **When** pracownik otwiera
   formularz, **Then** widzi pola wszystkich atrybutów kategorii, wymagane oznaczone, aktualne wartości
   i kompletność „7/9”.
2. **Given** otwarty formularz, **When** pracownik uzupełnia brakujące wymagane pole, **Then** kompletność
   zmienia się na „8/9” jeszcze przed zapisem.
3. **Given** atrybut tak/nie z wartością „nie” i liczbowy z wartością 0, **When** liczona jest kompletność,
   **Then** oba są uzupełnione; pole tekstowe z samymi spacjami nie jest.
4. **Given** atrybut wielowartościowy (np. autorzy), **When** pracownik dodaje drugą i trzecią wartość,
   **Then** wszystkie zostają zapisane.
5. **Given** liczba wpisana z przecinkiem „12,5”, **When** produkt jest zapisany, **Then** zapisana wartość
   to 12,5; „1,23456” jest odrzucone z komunikatem o maksymalnie 4 miejscach po przecinku.
6. **Given** produkt ACTIVE, **When** pracownik czyści wymagane pole i zapisuje, **Then** zapis jest odrzucony,
   a przy polu widać komunikat, że jest wymagane dla produktu aktywnego.
7. **Given** udany zapis, **When** pracownik wraca do listy, **Then** lista pokazuje ten sam widok co przed
   wejściem w produkt (filtry, strona) z zaktualizowanym produktem.

---

### User Story 2 - Nowy produkt (Priority: P1)

Pracownik zakłada nowy produkt: podaje EAN i nazwę, wybiera kategorię-liść — formularz pokazuje pola atrybutów
tej kategorii — uzupełnia je i zapisuje jako DRAFT albo, przy komplecie, jako ACTIVE.

**Why this priority**: bez zakładania produktów katalog nie rośnie; wymagane wprost.

**Independent Test**: nowy produkt zapisany przez formularz pojawia się na liście z poprawną kompletnością.

**Acceptance Scenarios**:

1. **Given** pusty formularz, **When** pracownik wybiera kategorię, **Then** pojawiają się pola jej atrybutów.
2. **Given** formularz bez kompletu wymaganych atrybutów, **When** pracownik zapisuje jako DRAFT, **Then**
   produkt powstaje; **When** jako ACTIVE, **Then** zapis jest odrzucony z błędami przy brakujących polach.
3. **Given** EAN z błędną cyfrą kontrolną albo używany już przez inny produkt, **When** pracownik zapisuje,
   **Then** przy polu EAN widać odpowiedni komunikat.
4. **Given** wybór kategorii, **When** pracownik szuka kategorii, **Then** może wybrać tylko kategorię-liść.

---

### User Story 3 - Równoczesna edycja (Priority: P1)

Dwie osoby otwierają ten sam produkt. Pierwsza zapisuje zmiany. Druga, zapisując później, dostaje czytelną
informację, że produkt zmienił się w międzyczasie — jej zmiany nie nadpisują cudzych, a wpisane dane
zostają w formularzu.

**Why this priority**: wymagane wprost; ciche nadpisanie cudzej pracy to utrata danych.

**Independent Test**: dwie karty z tym samym produktem; zapis w pierwszej, potem w drugiej → druga dostaje
komunikat o konflikcie, jej wpisane wartości są nadal w polach, a produkt ma wartości z pierwszego zapisu.

**Acceptance Scenarios**:

1. **Given** dwie otwarte edycje tego samego produktu, **When** pierwsza zapisuje, a potem druga, **Then**
   zapis drugiej jest odrzucony z komunikatem o zmianie dokonanej w międzyczasie.
2. **Given** odrzucony zapis, **When** pracownik patrzy na formularz, **Then** jego wpisane wartości są
   nadal w polach.
3. **Given** odrzucony zapis, **When** pracownik wybiera „Wczytaj aktualną wersję”, **Then** formularz
   pokazuje aktualne dane produktu (jego niezapisane zmiany są tracone dopiero po potwierdzeniu).

---

### User Story 4 - Zmiana kategorii (Priority: P2)

Pracownik zmienia kategorię produktu. Formularz od razu pokazuje pola nowej kategorii i listę wartości,
które zostaną usunięte przy zapisie, bo nowa kategoria ich nie przewiduje. Wartości atrybutów wspólnych
dla obu kategorii zostają. Produkt ACTIVE musi mieć komplet wymaganych atrybutów nowej kategorii albo
pracownik świadomie przełącza go na DRAFT.

**Why this priority**: wymagane wprost (zmiana kategorii dozwolona, los wartości opisany); rzadsze niż edycja.

**Independent Test**: zmiana kategorii w formularzu pokazuje ostrzeżenie z wartościami do usunięcia; po
zapisie produkt ma tylko atrybuty nowej kategorii.

**Acceptance Scenarios**:

1. **Given** produkt z wartościami „Autor”, „Wydawnictwo”, „Seria kryminalna”, **When** pracownik zmienia
   kategorię na taką bez „Serii kryminalnej”, **Then** widzi ostrzeżenie „Zostaną usunięte: Seria
   kryminalna = …”, a „Autor” i „Wydawnictwo” zostają w polach.
2. **Given** zmieniona kategoria, **When** pracownik anuluje (wraca do poprzedniej kategorii przed zapisem),
   **Then** żadna wartość nie przepada.
3. **Given** produkt ACTIVE i nowa kategoria z wymaganym atrybutem bez wartości, **When** pracownik zapisuje,
   **Then** zapis jest odrzucony z błędem przy tym polu; **When** uzupełni pole albo przełączy status na DRAFT,
   **Then** zapis się udaje.

---

### User Story 5 - Dodanie brakującej wartości słownika (Priority: P2)

Pracownik szuka wartości w polu słownikowym (np. wydawnictwa), nie znajduje jej i dodaje ją z poziomu
formularza. Jeśli taka wartość już istnieje (inna wielkość liter, dodatkowe spacje), zostaje wybrana istniejąca.

**Why this priority**: wymagane wprost; bez tego brak wartości blokuje uzupełnienie produktu.

**Independent Test**: dodanie nowej wartości z formularza sprawia, że jest wybrana w polu i dostępna w podpowiedziach
innych produktów; dodanie „  znak ” przy istniejącym „Znak” wybiera „Znak” bez tworzenia nowej pozycji.

**Acceptance Scenarios**:

1. **Given** pole słownikowe i wpisana fraza bez dopasowań, **When** pracownik wybiera „Dodaj „…””,
   **Then** wartość zostaje dodana do słownika i wybrana w polu.
2. **Given** słownik z wartością „Wydawnictwo Znak”, **When** pracownik dodaje „  wydawnictwo   ZNAK ”,
   **Then** wybrana zostaje istniejąca „Wydawnictwo Znak”, a słownik nie zmienia się.
3. **Given** dwie osoby dodające tę samą wartość jednocześnie, **When** obie kończą, **Then** w słowniku jest
   jedna pozycja, a obie mają ją wybraną.

---

### Edge Cases

- Produkt nie istnieje (zły adres): komunikat i powrót do listy zamiast pustego formularza.
- Zmiana kategorii na taką, która ma te same atrybuty: brak ostrzeżenia o usuwanych wartościach.
- Wartość słownikowa w atrybucie jednowartościowym — wybór nowej zastępuje poprzednią.
- Powtórzona wartość w atrybucie wielowartościowym — zapisywana raz.
- Pole liczbowe z wartością spoza zakresu lub z literami — błąd przy polu, zapis niemożliwy.
- Opuszczenie formularza z niezapisanymi zmianami — ostrzeżenie przed utratą zmian.
- Błędy kilku pól naraz — wszystkie widoczne jednocześnie przy właściwych polach.
- Dodanie wartości słownika i porzucenie formularza bez zapisu — wartość zostaje w słowniku (jest poprawną
  pozycją słownika niezależnie od produktu).
- Produkt w trakcie zmiany masowej (spec 004) zmienia wersję — formularz traktuje to jak zwykły konflikt.

## Requirements *(mandatory)*

### Functional Requirements

**Wejście i pola**

- **FR-001**: Lista MUST umożliwiać otwarcie formularza edycji produktu (klik w wiersz) i utworzenie nowego
  produktu; powrót z formularza MUST przywracać poprzedni widok listy.
- **FR-002**: Formularz MUST pokazywać EAN, nazwę, kategorię (tylko liście, z wyszukiwaniem po ścieżce)
  i status (DRAFT/ACTIVE).
- **FR-003**: Formularz MUST pokazywać pola wszystkich atrybutów obowiązujących w kategorii produktu (z
  odziedziczonymi), z oznaczeniem wymaganych i nazwą atrybutu; pola zmieniają się natychmiast po zmianie kategorii.
- **FR-004**: Pole MUST odpowiadać typowi atrybutu: tekst; liczba (przecinek lub kropka, do 4 miejsc po
  przecinku); tak/nie; wartość słownika wybierana z podpowiedzi (bez ładowania całego słownika).
- **FR-005**: Atrybut wielowartościowy MUST przyjmować wiele wartości (dodawanie i usuwanie pojedynczych).
- **FR-006**: Formularz MUST pokazywać kompletność „uzupełnione/wymagane” liczoną na bieżąco tą samą regułą
  co system (false i 0 uzupełnione; pusty tekst, same spacje, brak wartości — nie).

**Zapis i walidacja**

- **FR-007**: Zapis MUST przechodzić przez walidację systemu (jedna reguła dla wszystkich ścieżek zmiany
  produktu); wynik systemu jest rozstrzygający, a jego błędy MUST trafiać do pól.
- **FR-007a**: Formularz MUST sprawdzać przed wysłaniem reguły formatu i wymagalności (liczba ≤ 4 miejsca po
  przecinku, długości tekstów, EAN-13 z cyfrą kontrolną, komplet wymaganych przy ACTIVE) i przy takich błędach
  MUST NOT wysyłać zapisu; reguły wymagające danych systemu (unikalność EAN, wersja, przynależność wartości
  do słownika) sprawdza wyłącznie system.
- **FR-008**: Odrzucony zapis MUST pokazywać wszystkie błędy naraz przy właściwych polach (EAN, nazwa,
  kategoria, poszczególne atrybuty), czytelnym językiem.
- **FR-009**: Udany zapis MUST potwierdzać zapis i zostawiać użytkownika w formularzu z aktualnym stanem
  produktu (kompletność, data modyfikacji, nowa wersja do kolejnego zapisu); po utworzeniu produktu adres
  MUST wskazywać edycję tego produktu, tak by odświeżenie nie tworzyło duplikatu.
- **FR-010**: Opuszczenie formularza z niezapisanymi zmianami MUST ostrzegać przed ich utratą.

**Zmiana kategorii (decyzje 4 i 5)**

- **FR-011**: Po zmianie kategorii formularz MUST pokazywać listę wartości (atrybut = wartość), które zostaną
  usunięte przy zapisie, zanim zapis nastąpi; wartości atrybutów wspólnych MUST zostać w polach.
- **FR-012**: Wartości atrybutów spoza nowej kategorii MUST być usuwane dopiero przy zapisie; powrót do poprzedniej
  kategorii przed zapisem MUST przywracać je w formularzu.
- **FR-013**: Produkt ACTIVE po zmianie kategorii MUST mieć komplet wymaganych atrybutów nowej kategorii
  w tym samym zapisie; inaczej zapis MUST być odrzucony z błędami przy brakujących polach. Przełączenie na DRAFT
  w tym samym zapisie MUST być dozwolone. System nigdy sam nie zmienia statusu.

**Równoczesna edycja**

- **FR-014**: Zapis MUST być odrzucony, jeśli produkt zmienił się od momentu wczytania formularza (ktokolwiek
  i jakkolwiek go zapisał), z komunikatem o konflikcie.
- **FR-015**: Po konflikcie wpisane dane MUST zostać w formularzu; użytkownik MUST móc wczytać aktualną wersję
  produktu (po potwierdzeniu utraty swoich zmian). Formularz MUST NOT oferować nadpisania cudzych zmian ani
  automatycznego scalania — kolejny zapis wymaga wczytania aktualnej wersji.

**Słownik z formularza**

- **FR-016**: Pole słownikowe MUST umożliwiać dodanie wartości, której nie ma w podpowiedziach; wartość MUST
  trafić do słownika od razu (niezależnie od zapisu produktu) i zostać wybrana w polu.
- **FR-017**: Dodanie wartości równej istniejącej po normalizacji (wielkość liter, spacje) MUST wybrać istniejącą
  pozycję bez tworzenia nowej — również przy równoczesnym dodaniu przez dwie osoby.

### Key Entities

- **Produkt w formularzu**: EAN, nazwa, kategoria, status, wersja odczytana przy otwarciu (do wykrycia
  konfliktu), wartości atrybutów pogrupowane po atrybucie, kompletność.
- **Definicja pola atrybutu**: atrybut obowiązujący w kategorii — nazwa, typ, wielowartościowość, wymagalność,
  słownik (dla typu słownikowego).
- **Wartość słownika**: pozycja do wyboru lub dodania (postać wyświetlana, identyfikator).
- **Podgląd zmiany kategorii**: lista (atrybut, wartości) do usunięcia przy zapisie.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Formularz istniejącego produktu z ~25 atrybutami otwiera się z danymi w ≤ 1 s na pełnych danych.
- **SC-002**: Zapis produktu (z walidacją) kończy się potwierdzeniem lub błędami w ≤ 1 s.
- **SC-003**: Pola nowej kategorii i lista usuwanych wartości pojawiają się w ≤ 1 s od zmiany kategorii.
- **SC-004**: Podpowiedzi wartości słownika pojawiają się w ≤ 300 ms (słownik 25 000 wartości).
- **SC-005**: W 100% scenariuszy konfliktu (US3) zapis drugiej osoby jest odrzucony, a jej wpisane dane pozostają
  w formularzu; produkt ma dane z pierwszego zapisu.
- **SC-006**: W 100% przypadków testowych produkt ACTIVE po zapisie (formularz, zmiana kategorii) ma komplet
  wymaganych atrybutów; żaden scenariusz nie zostawia ACTIVE bez kompletu.
- **SC-007**: Dodanie wartości różniącej się od istniejącej tylko wielkością liter/spacjami nigdy nie tworzy
  duplikatu (także przy dwóch równoczesnych dodaniach).

## Assumptions

- Reguły zapisu, walidacji, niezmiennika ACTIVE, słownika i EAN-13 pochodzą ze specu 001 (już zaimplementowane);
  ten spec dodaje wejście z listy, formularz i obsługę konfliktu po stronie użytkownika.
- Powrót do listy — przyciskiem lub „wstecz”, z zachowanymi filtrami listy.
- Kolejność pól atrybutów: najpierw wymagane, potem opcjonalne, w każdej grupie alfabetycznie.
- Edycja kategorii i definicji atrybutów, usuwanie produktów i historia zmian — poza zakresem (README).
- Brak logowania — konflikt nie pokazuje, kto zapisał zmiany.
