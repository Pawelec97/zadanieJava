# Quickstart: weryfikacja 001

## Wymagania

- Docker + plugin compose w WSL; polecenia uruchamiane w WSL z katalogu `/mnt/d/zadanieJava`.
- Testy: JDK 21 w WSL (`sudo apt install -y openjdk-21-jdk-headless`); uruchamianie w WSL:
  `cd /mnt/d/zadanieJava/backend && ./mvnw test` (research R10).

## 1. Pierwszy start od zera (US1, SC-001)

```bash
docker compose down -v && time docker compose up -d --build
docker compose logs -f backend        # postęp generatora, koniec: "Started CatalogApplication"
```

Oczekiwane: w trakcie front (`http://localhost:3000`) pokazuje „Trwa ładowanie danych…”
([contracts/readiness.md](contracts/readiness.md)); od startu do `Started` ≤ 5 min.

## 2. Liczności i rozkład (SC-003, SC-005)

```bash
docker compose exec db psql -U catalog -d catalog
```

Sprawdzić zapytaniami: liczność każdej tabeli (±10% celu), średnią liczbę wartości na produkt,
udział DRAFT (25–35%) i kompletnych DRAFT-ów, maksymalną głębokość drzewa (6) i liczbę różnych
głębokości liści (≥ 3), udział top 1% wartości słownika w użyciach (≥ 30%).

## 3. Niezmienniki na całej bazie (SC-004)

Zapytania, które MUSZĄ zwrócić 0 wierszy:
- ACTIVE z `required_filled <> required_total`;
- produkt, którego zapisana kompletność różni się od przeliczonej z wartości i efektywnych atrybutów;
- duplikaty `(dictionary_id, normalized_value)`;
- EAN o błędnej cyfrze kontrolnej; produkt w kategorii, która nie jest liściem;
- przypisanie opcjonalne w poddrzewie przypisania wymaganego (FR-005a).

Te same zapytania są w teście integracyjnym niezmienników (na małym zbiorze danych).

## 4. Idempotencja (US1, SC-002)

```bash
docker compose restart backend && docker compose logs backend | grep -i flyway
```

Oczekiwane: Flyway „Schema is up to date”, liczności bez zmian, start w kilka sekund.

## 5. Testy reguł (SC-006)

Testy jednostkowe: `isFilled`, kompletność z dziedziczeniem i zaostrzeniem, EAN-13, skala liczby.
Testy integracyjne (Testcontainers): odmowa ACTIVE bez kompletu, odmowa kategorii nie-liścia,
duplikat słownika (również równoczesny), powtórzony EAN, niezmienniki po generatorze.
