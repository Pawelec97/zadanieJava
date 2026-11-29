# Feature Specification: Zmiana masowa

**Feature Branch**: brak — praca na `main`, katalog `specs/004-bulk-update`

**Created**: 2026-11-29

**Status**: Draft

**Input**: User description: "Zmiana masowa wartości atrybutu: zaznaczenie na liście kilku produktów (także
z różnych stron) albo wszystkich spełniających bieżące filtry (dziesiątki tysięcy) i ustawienie wartości
wybranego atrybutu; przed startem liczba produktów i wartość. Operacja w tle: potwierdzenie przyjęcia, postęp,
status pod własnym adresem (odświeżenie/opuszczenie strony), raport: zmienione, pominięte z licznikami per powód,
nieudane. Zbiór ustalany przy starcie. Reguły (decyzje 8–11): częściowy sukces; atrybut spoza kategorii →
pominięty; wyczyszczenie/niepoprawna wartość wymaganego w ACTIVE → pominięty; wielowartościowy — zastąp;
ta sama walidacja co formularz; wersja produktu podbijana. Wydajność: dziesiątki tysięcy w rozsądnym czasie,
bez blokowania innych. Poza zakresem: „dodaj do istniejących”, cofanie, wiele instancji, harmonogram."

## Clarifications

### Session 2026-11-29

- Q: Co z produktem zmienionym w formularzu po uruchomieniu operacji, zanim operacja do niego dotarła? → A: Operacja
  stosuje wartość do aktualnego stanu produktu w chwili przetwarzania (zmiany innych pól zostają); kolizja w tej samej
  chwili → jedno ponowienie, potem „nieudany: zmieniony równolegle”; formularz otwarty przed operacją dostaje konflikt.
- Q: Czy zmiana masowa oferuje „wyczyść wartość”? → A: Tak, obok wyboru wartości; ACTIVE z wymaganym atrybutem
  pomijane z powodem „wymagany dla produktu aktywnego” (decyzja 10).
- Q: Co z ręcznym zaznaczeniem po zmianie filtrów? → A: Zmiana filtra czyści zaznaczenie z informacją („Wyczyszczono
  zaznaczenie N produktów”); zmiana strony i sortowania — zaznaczenie zostaje.
- Q: Jaki czas dla ~25 000 produktów jest akceptowalny? → A: ≤ 5 min (postęp co ≤ 5 s); operacja w tle.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Ustawienie wartości dla wszystkich produktów z filtra (Priority: P1)

Pracownik filtruje listę (np. kategoria + fraza), wybiera „Zaznacz wszystkie spełniające filtry (N)”, wybiera
atrybut i wartość (np. Wydawnictwo = Znak), widzi podsumowanie „Ustawisz Wydawnictwo = Znak dla N produktów”
i uruchamia operację. Od razu widzi, że operacja została przyjęta, i śledzi postęp aż do raportu.

**Why this priority**: to istota zmiany masowej z treści zadania — operacja na dziesiątkach tysięcy produktów.

**Independent Test**: uruchomienie operacji dla filtra z kilkoma tysiącami produktów kończy się raportem; produkty
spełniające reguły mają nową wartość, nowe daty modyfikacji i nowe wersje.

**Acceptance Scenarios**:

1. **Given** lista przefiltrowana do N produktów, **When** pracownik zaznacza wszystkie spełniające filtry, **Then**
   widzi liczbę N (nie tylko produkty z bieżącej strony).
2. **Given** wybrany atrybut i wartość, **When** pracownik potwierdza, **Then** operacja zostaje przyjęta
   natychmiast (bez czekania na przetworzenie), a pracownik widzi stronę statusu z postępem.
3. **Given** operacja w toku, **When** pracownik odświeża stronę albo wraca do niej później z listy, **Then** widzi
   aktualny postęp lub raport końcowy.
4. **Given** zakończona operacja, **When** pracownik ogląda raport, **Then** widzi: wszystkich, zmienionych,
   pominiętych (z licznikiem dla każdego powodu) i nieudanych; suma = wszystkich.
5. **Given** filtr, który po uruchomieniu operacji zaczyna obejmować nowe produkty, **When** operacja trwa, **Then**
   nowe produkty nie są zmieniane (zbiór ustalony przy starcie).

---

### User Story 2 - Reguły produktu zachowane w zmianie masowej (Priority: P1)

Wśród zaznaczonych produktów są takie, w których zmiana byłaby niedozwolona: atrybut nie należy do ich kategorii
albo wyczyszczenie wymaganego atrybutu złamałoby regułę produktu aktywnego. Te produkty są pomijane z powodem,
pozostałe zmieniają się normalnie.

**Why this priority**: niezmiennik ACTIVE obowiązuje „niezależnie od ścieżki zmiany”; bulk to ścieżka najbardziej
narażona na jego złamanie.

**Independent Test**: operacja na mieszanym zbiorze (różne kategorie, ACTIVE i DRAFT) — w raporcie liczniki powodów
odpowiadają faktycznym przypadkom, a po operacji żaden produkt ACTIVE nie ma brakującego wymaganego atrybutu.

**Acceptance Scenarios**:

1. **Given** produkty z kategorii z atrybutem „Wydawnictwo” i bez niego, **When** ustawiane jest Wydawnictwo = Znak,
   **Then** pierwsze się zmieniają, drugie są pominięte z powodem „atrybut nie należy do kategorii produktu”.
2. **Given** produkt ACTIVE, w którym atrybut jest wymagany, **When** operacja czyści ten atrybut, **Then** produkt
   jest pominięty z powodem „wymagany dla produktu aktywnego” i pozostaje ACTIVE z poprzednią wartością; produkty
   DRAFT są czyszczone normalnie.
3. **Given** atrybut wielowartościowy z wartościami [Kowalski, Nowak], **When** ustawiana jest wartość „Wiśniewska”,
   **Then** produkt ma wyłącznie [Wiśniewska].
4. **Given** produkt DRAFT bez kompletu, **When** operacja uzupełnia ostatni brakujący wymagany atrybut, **Then**
   kompletność produktu rośnie (np. „8/9” → „9/9”), a status się nie zmienia.
5. **Given** produkt zmieniony przez operację, **When** ktoś zapisuje formularz otwarty przed operacją, **Then**
   dostaje konflikt zamiast nadpisać zmianę masową.

---

### User Story 3 - Ręczne zaznaczenie kilku produktów (Priority: P2)

Pracownik zaznacza pojedyncze produkty w wierszach — także na kilku stronach i po zmianie sortowania — i uruchamia
tę samą operację tylko dla nich.

**Why this priority**: wymagane wprost („ręcznie kilka”); częsty przypadek drobnych poprawek.

**Independent Test**: zaznaczenie 3 produktów z dwóch stron i uruchomienie operacji zmienia dokładnie te 3 produkty.

**Acceptance Scenarios**:

1. **Given** zaznaczone 2 produkty na stronie 1 i 1 na stronie 3, **When** pracownik otwiera zmianę masową, **Then**
   widzi „3 produkty”, a operacja obejmuje dokładnie je.
2. **Given** zaznaczone produkty, **When** pracownik zmienia filtr, **Then** zaznaczenie jest czyszczone z informacją
   (żeby nie zmienić produktów, których już nie widać).
3. **Given** brak zaznaczenia, **When** pracownik patrzy na przycisk zmiany masowej, **Then** przycisk jest nieaktywny.

---

### User Story 4 - Praca innych w trakcie operacji (Priority: P2)

W czasie trwania operacji na dziesiątkach tysięcy produktów inni pracownicy normalnie przeglądają listę i zapisują
produkty w formularzu.

**Why this priority**: operacja w tle nie może zatrzymać panelu; wymagane wprost („nie blokuje pracy”).

**Independent Test**: w trakcie operacji na ~25 000 produktów lista i zapis formularza odpowiadają w czasach ze
specu 002/003.

**Acceptance Scenarios**:

1. **Given** operacja w toku, **When** ktoś otwiera listę lub zapisuje produkt spoza operacji, **Then** odpowiedź
   przychodzi w zwykłym czasie.
2. **Given** operacja w toku i równoczesny zapis z formularza produktu objętego operacją, **When** oba zapisy
   się spotkają, **Then** żaden nie nadpisuje drugiego po cichu: formularz dostaje konflikt albo produkt w operacji
   jest liczony jako nieudany z powodem „zmieniony równolegle”.

---

### Edge Cases

- Zero zaznaczonych produktów — operacji nie da się uruchomić.
- Wartość słownika spoza słownika atrybutu albo wartość niezgodna z typem (np. tekst w liczbie) — operacja jest
  odrzucona przed startem z komunikatem (nie dla każdego produktu osobno).
- Produkt już ma ustawianą wartość — liczony jako zmieniony (zapis idempotentny), wersja i data rosną.
- Restart systemu w trakcie operacji — operacja kończy się statusem „przerwana” z raportem dotychczasowych wyników;
  wznowienie — poza zakresem.
- Druga operacja uruchomiona w trakcie pierwszej — czeka w kolejce (status „oczekuje”) i startuje po pierwszej.
- Bardzo duży zbiór (cały katalog, 200 000) — dopuszczalny; czas proporcjonalnie dłuższy, postęp widoczny.
- Raport z tysiącami pominięć — liczniki per powód zamiast pełnej listy; przykładowe produkty dla każdego powodu.

## Requirements *(mandatory)*

### Functional Requirements

**Zaznaczanie i uruchomienie**

- **FR-001**: Lista MUST umożliwiać zaznaczanie pojedynczych produktów (zachowane między stronami i sortowaniami
  w obrębie tych samych filtrów) oraz zaznaczenie „wszystkich spełniających bieżące filtry” z ich liczbą.
- **FR-002**: Zmiana filtrów (fraza, kategoria, status, filtr słownikowy) MUST czyścić ręczne zaznaczenie
  z informacją „Wyczyszczono zaznaczenie N produktów”; zmiana strony, rozmiaru strony i sortowania MUST NOT.
- **FR-003**: Użytkownik MUST wybrać atrybut i wartość zgodną z typem atrybutu (wartość słownikowa z podpowiedzi
  słownika atrybutu) albo opcję „wyczyść wartość”; przed uruchomieniem MUST widzieć podsumowanie: atrybut,
  wartość i liczbę produktów.
- **FR-004**: Niepoprawna definicja operacji (atrybut nie istnieje, wartość niezgodna z typem lub spoza słownika
  atrybutu, brak produktów) MUST być odrzucona przed startem z błędami przy polach.
- **FR-005**: Uruchomienie MUST od razu zwracać potwierdzenie z identyfikatorem operacji; przetwarzanie odbywa się
  w tle.
- **FR-006**: Zbiór produktów MUST być ustalany w chwili uruchomienia (dla „wszystkich spełniających filtry” —
  produkty spełniające filtry w tym momencie).

**Przetwarzanie (decyzje 8–11)**

- **FR-007**: Każdy produkt MUST przechodzić tę samą walidację co zapis z formularza; produkt, który by jej
  nie przeszedł, MUST być pominięty z powodem, a reszta zmieniona (częściowy sukces).
- **FR-008**: Produkt, w którego kategorii (z przodkami) nie ma atrybutu, MUST być pominięty z powodem
  „atrybut nie należy do kategorii”.
- **FR-009**: Produkt ACTIVE, w którym zmiana zostawiłaby wymagany atrybut bez wartości, MUST być pominięty z powodem
  „wymagany dla produktu aktywnego”; system MUST NOT zmieniać statusu produktu.
- **FR-010**: Dla atrybutu wielowartościowego ustawiana wartość MUST zastępować wszystkie dotychczasowe.
- **FR-011**: Każda zmiana produktu MUST aktualizować jego kompletność, datę modyfikacji i wersję (zapis otwarty
  wcześniej w formularzu dostaje konflikt).
- **FR-012**: Operacja MUST stosować wartość do aktualnego stanu produktu w chwili jego przetwarzania (zmiany innych
  pól wprowadzone po uruchomieniu zostają). Kolizja z zapisem w tej samej chwili MUST NOT nadpisać niczego po cichu:
  operacja ponawia produkt raz, a przy ponownej kolizji liczy go jako nieudany z powodem „zmieniony równolegle”.
- **FR-013**: Błąd przetwarzania jednego produktu MUST NOT przerywać operacji — produkt jest liczony jako nieudany.

**Status i raport**

- **FR-014**: Operacja MUST mieć własny adres ze statusem (oczekuje / w toku / zakończona / przerwana), postępem
  (przetworzone / wszystkie) i licznikami, aktualizowanymi w trakcie; status MUST przetrwać odświeżenie strony.
- **FR-015**: Raport MUST zawierać: wszystkich, zmienionych, pominiętych z licznikiem per powód, nieudanych
  (suma = wszystkich) oraz dla każdego powodu kilka przykładowych produktów (z linkiem do formularza).
- **FR-016**: Lista MUST pokazywać dostęp do ostatnich operacji (co najmniej ostatniej uruchomionej), by można
  było wrócić do statusu po opuszczeniu strony.
- **FR-017**: Operacje MUST być wykonywane po kolei; operacja uruchomiona w trakcie innej czeka w kolejce.
- **FR-018**: Operacja w toku podczas restartu systemu MUST zostać oznaczona jako przerwana z zachowaniem dotychczasowych
  wyników.

**Wydajność**

- **FR-019**: Operacja MUST przetwarzać produkty partiami tak, by inni użytkownicy mogli w tym czasie normalnie
  korzystać z listy i formularza (bez długich blokad).

### Key Entities

- **Operacja zmiany masowej**: atrybut, wartość (albo „wyczyść”), status, liczności (wszystkich, przetworzonych,
  zmienionych, pominiętych, nieudanych), czas utworzenia, startu i końca, opis źródła (ręczny wybór / filtry).
- **Pozycja operacji**: produkt ze zbioru ustalonego przy starcie i jego wynik (zmieniony / pominięty z powodem /
  nieudany z powodem).
- **Zaznaczenie na liście**: zbiór identyfikatorów produktów albo „wszystkie spełniające filtry” (kryteria listy).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Uruchomienie operacji (także dla 25 000 produktów) zwraca potwierdzenie w ≤ 2 s.
- **SC-002**: Operacja na 25 000 produktów kończy się w ≤ 5 min; postęp na stronie statusu odświeża się co ≤ 5 s.
- **SC-003**: W trakcie operacji z SC-002 lista (strona 1 z licznikiem) i zapis formularza produktu spoza operacji
  odpowiadają w ≤ 1 s.
- **SC-004**: Po każdej operacji 0 produktów ACTIVE z brakującym wymaganym atrybutem w całym katalogu.
- **SC-005**: W 100% operacji testowych suma zmienionych, pominiętych i nieudanych równa się liczbie produktów
  w zbiorze, a liczniki powodów odpowiadają faktycznym przypadkom.
- **SC-006**: 0 przypadków cichego nadpisania równoległej zmiany produktu (formularz vs operacja).

## Assumptions

- Reguły zapisu produktu, słownika i kryteria listy pochodzą ze speców 001–003; zmiana masowa nie wprowadza
  własnych reguł produktu.
- Jedna instancja systemu; jedna operacja przetwarzana naraz (kolejka). Wiele instancji, wznawianie przerwanych
  i cofanie operacji — poza zakresem (README).
- Raport przechowuje wynik każdego produktu, ale pokazuje liczniki i przykłady (nie pełną listę dziesiątek tysięcy).
- Tryb „dodaj do istniejących wartości” dla wielowartościowych — poza zakresem (README).
- Brak logowania — operacja nie ma autora.
