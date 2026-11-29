# Wymagania zadania (streszczenie treści)

## Model danych
- **Kategoria** — drzewo o dowolnej głębokości (np. Książki > Literatura > Kryminał).
  Kategoria definiuje atrybuty obowiązujące produkty w niej i we wszystkich podkategoriach.
- **Atrybut** — kod, nazwa, typ: tekst / liczba / tak-nie / wartość ze słownika.
  Może być wymagany i wielowartościowy (np. kilku autorów).
- **Słownik** — lista dozwolonych wartości atrybutu słownikowego. Bywa duży (dziesiątki tysięcy pozycji).
- **Produkt** — EAN (unikalny), nazwa, jedna kategoria, wartości atrybutów, status `DRAFT`/`ACTIVE`,
  data ostatniej modyfikacji.

**Niezmiennik:** produkt może być `ACTIVE` tylko z kompletem wymaganych atrybutów swojej kategorii
(łącznie z odziedziczonymi). Obowiązuje **cały czas**, niezależnie od ścieżki zmiany (formularz, zmiana masowa).

Szczegóły modelu nieopisane w zadaniu — decyzja autora.

## 1. Lista produktów
Kolumny: nazwa, EAN, pełna ścieżka kategorii, status, kompletność (np. `7/9` wymaganych), data modyfikacji.

Użytkownik może:
- szukać po fragmencie nazwy lub po EAN,
- zawęzić do kategorii (razem z podkategoriami),
- filtrować po statusie,
- filtrować po wartości wybranego atrybutu słownikowego („wszystkie produkty wydawnictwa X”),
- sortować po nazwie i dacie modyfikacji,
- stronicować.

Filtry, sortowanie i strona przetrwają odświeżenie przeglądarki; link do widoku można wysłać koledze.

## 2. Tworzenie i edycja produktu
- Formularz budowany dynamicznie z atrybutów kategorii; pola odpowiadają typom; wartości słownikowe z listy.
- Brakującą wartość słownika można dodać z poziomu formularza. Słownik nie może mieć duplikatów.
- Walidacja wymaganych pól i poprawności wartości.
- Zmiana kategorii produktu dozwolona; los wartości nieprzewidzianych przez nową kategorię — decyzja autora, opis w README.
- Ten sam produkt bywa edytowany jednocześnie przez dwie osoby.

## 3. Zmiana masowa
- Z listy: zaznaczenie produktów (ręcznie kilka albo wszystkie spełniające filtry — bywa kilkadziesiąt tysięcy)
  i ustawienie wartości wybranego atrybutu (np. wydawnictwa).
- Użytkownik chce wiedzieć, czym operacja się skończyła.

## 4. Dane
Sprawne działanie na wolumenie:
- 200 000 produktów
- ~500 kategorii, do 6 poziomów
- ~300 atrybutów
- słownik z 50 000 wartości
- średnio 20 wartości atrybutów na produkt (~4 mln wierszy)

Generator danych (przy starcie, skrypt lub migracja). Dane bez sensu biznesowego, ale z realistycznym rozkładem.

## Technologie i oddanie
- Backend Java/Kotlin, frontend React + TypeScript; reszta dowolna (zapytają o uzasadnienie).
- Bez logowania i uprawnień. AI dozwolone i zachęcane.
- Repo git z **niespłaszczoną historią commitów**.
- Uruchomienie najlepiej jednym poleceniem (`docker compose up`).
- Testy tam, gdzie potrzebne.
- README: kluczowe decyzje i rozważane alternatywy; uproszczenia i co dalej; jak wyglądała praca z AI.
