# Quickstart: weryfikacja 003

Pełne dane (001), działająca lista (002), `docker compose up` w WSL; testy jak w 002.

1. **Edycja (US1)**: z listy klik w produkt DRAFT „7/9” → pola wszystkich atrybutów kategorii, wymagane
   oznaczone; uzupełnić brakujące → kompletność rośnie na żywo; „12,5” w polu liczbowym zapisuje 12.5,
   „1,23456” — błąd przy polu; zapis jako ACTIVE przy komplecie; „wstecz” → lista z tymi samymi filtrami,
   produkt z nową datą i „9/9”.
2. **Nowy (US2)**: „Nowy produkt” → wybór liścia → pola kategorii; ACTIVE bez kompletu → błędy przy polach
   bez wysyłki; zły EAN → błąd; zapis DRAFT → adres edycji; F5 nie tworzy duplikatu.
3. **Konflikt (US3, SC-005)**: ten sam produkt w dwóch kartach; zapis w pierwszej, potem w drugiej →
   komunikat o konflikcie, wpisane dane zostają; „Wczytaj aktualną wersję” po potwierdzeniu pokazuje dane
   z pierwszego zapisu.
4. **Zmiana kategorii (US4)**: zmiana na kategorię bez części atrybutów → lista „Zostaną usunięte”; powrót
   do poprzedniej kategorii → wartości wracają; ACTIVE + brakujący wymagany w nowej kategorii → błąd przy
   polu; przełączenie na DRAFT → zapis przechodzi; po zapisie produkt ma tylko atrybuty nowej kategorii.
5. **Słownik (US5)**: wpisać nieistniejącą wartość → „Dodaj” → wybrana; „  ZNAK ” przy istniejącym „Znak” →
   wybrany istniejący, słownik bez zmian.
6. **Czasy (SC-001–004)**: otwarcie formularza, zapis, zmiana kategorii — ≤ 1 s; podpowiedzi ≤ 300 ms.
7. **Testy**: `ProductApiIT` (409, 400 per pole, zmiana kategorii, odczyt, słownik) i Vitest (kompletność,
   liczby, payload, podgląd usuwanych wartości).
