# Quickstart: weryfikacja 004

Pełne dane, `docker compose up` (WSL); testy jak w 002/003.

1. **Filtr (US1)**: lista z filtrem atrybut słownikowy + wartość → „Zaznacz wszystkie spełniające filtry (N)” →
   atrybut i wartość → podsumowanie → start → strona statusu z postępem; F5 w trakcie → postęp dalej; raport:
   suma liczników = N.
2. **Reguły (US2)**: wyczyszczenie wymaganego atrybutu na mieszanym zbiorze (ACTIVE i DRAFT, kilka kategorii) →
   pominięcia `REQUIRED_FOR_ACTIVE` i `ATTRIBUTE_NOT_IN_CATEGORY` z przykładami; zapytanie niezmiennika
   (001 quickstart §3) → 0.
3. **Ręczny wybór (US3)**: 2 produkty ze strony 1, 1 ze strony 3 → „3 produkty”; zmiana filtra → zaznaczenie
   wyczyszczone z informacją.
4. **Równoległa praca (US4, SC-003)**: w trakcie operacji na ~23 tys. produktów — czas listy i zapisu formularza
   produktu spoza operacji (≤ 1 s); formularz produktu objętego operacją otwarty przed nią → `409` przy zapisie.
5. **Czas (SC-001/002)**: start ≤ 2 s; ~23 tys. produktów ≤ 5 min → wynik do `readme-notes.md`.
6. **Restart**: `docker compose restart backend` w trakcie → status „przerwana” z dotychczasowymi wynikami.
7. **Testy**: `BulkJobIT` (+ dotychczasowe).
