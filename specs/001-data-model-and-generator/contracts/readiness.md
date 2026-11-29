# Contract: gotowość systemu w trakcie ładowania danych

Spec 001 nie wystawia API biznesowego (lista, formularz i bulk to specy 002–004). Jedynym
kontraktem zewnętrznym jest zachowanie przy starcie (FR-020a, Clarifications Q2).

## Backend

| Stan | `GET /api/actuator/health` |
|---|---|
| Ładowanie danych (migracje Flyway w toku) | brak odpowiedzi — serwer HTTP jeszcze nie nasłuchuje |
| Gotowy | `200 {"status":"UP"}` |

Postęp ładowania raportowany w logach backendu (etap + liczba rekordów), np.
`Generator: products 120000/200000`.

## Frontend (nginx)

| Odpowiedź na `/api/...` | Co widzi użytkownik |
|---|---|
| `502` / `503` / `504` / błąd sieci | „Trwa ładowanie danych…” + ponawianie co kilka sekund |
| `200` z health `UP` | normalny widok |

Uwaga: przy tym kontrakcie front nie odróżnia „ładowanie” od „backend padł”. Akceptowalne dla
środowiska deweloperskiego; opis w README.
