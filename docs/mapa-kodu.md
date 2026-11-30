# Mapa kodu

[← README](../README.md)

Gdzie w repozytorium jest każda część rozwiązania. Każdy plik ma jedno zdanie opisu i link do rozdziału, który
wyjaśnia decyzje. Same decyzje są opisane w [architektura.md](architektura.md).

**Spis treści:** [Backend](#backend) · [Baza danych](#baza-danych) · [Konfiguracja](#konfiguracja) ·
[API](#api) · [Frontend](#frontend) · [Testy](#testy) · [Uruchamianie i pliki pomocnicze](#uruchamianie-i-pliki-pomocnicze)

---

## Backend

Kod jest w [`backend/src/main/java/com/pawelec97/catalog/`](../backend/src/main/java/com/pawelec97/catalog). Każdy pakiet odpowiada jednemu
obszarowi i ma te same warstwy: `web` (kontrolery), `web/dto` (żądania i odpowiedzi API), `web/mapper` (MapStruct),
`service` (interfejs i implementacja), `repository` (Spring Data JPA i zapytania JDBC), `domain` (encje i reguły).
Dlaczego tak: [jak zbudowana jest aplikacja](architektura.md#1-jak-zbudowana-jest-aplikacja).

### `product`: produkt, jego zapis i lista

| Plik | Co robi | Więcej |
|---|---|---|
| [`ProductService`](../backend/src/main/java/com/pawelec97/catalog/product/service/ProductService.java), [`ProductServiceImpl`](../backend/src/main/java/com/pawelec97/catalog/product/service/ProductServiceImpl.java) | **jedyne miejsce zapisu produktu**: walidacja, wartości, kompletność i wersja w jednej transakcji; odczyt do formularza i lista | [reguła produktu aktywnego](architektura.md#3-produkt-aktywny) |
| [`ProductValidator`](../backend/src/main/java/com/pawelec97/catalog/product/service/ProductValidator.java) | sprawdza produkt i zbiera wszystkie błędy naraz, żeby pokazać je przy polach | jw. |
| [`ProductCommand`](../backend/src/main/java/com/pawelec97/catalog/product/service/ProductCommand.java) | dane do zapisu produktu, wspólne dla formularza i zmiany masowej |  |
| [`AttributeValueRules`](../backend/src/main/java/com/pawelec97/catalog/product/domain/AttributeValueRules.java) | reguła „wartość jest wypełniona” i liczenie kompletności; używa jej też generator | jw. |
| [`Ean13`](../backend/src/main/java/com/pawelec97/catalog/product/domain/Ean13.java) | sprawdza format i cyfrę kontrolną EAN-13 | [EAN jako tekst](architektura.md#ean-jako-tekst) |
| [`Product`](../backend/src/main/java/com/pawelec97/catalog/product/domain/Product.java), [`ProductAttributeValue`](../backend/src/main/java/com/pawelec97/catalog/product/domain/ProductAttributeValue.java), [`ProductStatus`](../backend/src/main/java/com/pawelec97/catalog/product/domain/ProductStatus.java) | encje JPA produktu i wartości atrybutu, status aktywny/szkic | [model danych](architektura.md#2-model-danych) |
| [`AttributeValue`](../backend/src/main/java/com/pawelec97/catalog/product/domain/AttributeValue.java), [`EffectiveAttribute`](../backend/src/main/java/com/pawelec97/catalog/product/domain/EffectiveAttribute.java) | wartość atrybutu i atrybut obowiązujący w kategorii, bez zależności od JPA |  |
| [`ProductRepository`](../backend/src/main/java/com/pawelec97/catalog/product/repository/ProductRepository.java), [`ProductAttributeValueRepository`](../backend/src/main/java/com/pawelec97/catalog/product/repository/ProductAttributeValueRepository.java) | zapis produktu i jego wartości (Spring Data JPA) |  |
| [`JdbcProductDetailsRepository`](../backend/src/main/java/com/pawelec97/catalog/product/repository/JdbcProductDetailsRepository.java) | odczyt produktu do formularza dwoma zapytaniami, niezależnie od liczby atrybutów | [formularz](architektura.md#5-formularz-produktu) |
| [`JdbcProductListRepository`](../backend/src/main/java/com/pawelec97/catalog/product/repository/JdbcProductListRepository.java) | zapytanie SQL listy: strona wyników i liczba wszystkich wyników | [lista](architektura.md#4-lista-z-filtrami), [wydajność](wydajnosc.md) |
| [`ProductFilterSql`](../backend/src/main/java/com/pawelec97/catalog/product/repository/ProductFilterSql.java) | warunek `WHERE` z filtrów listy; ten sam wyznacza produkty zmiany masowej „wszystkie spełniające filtry” | jw. |
| [`ProductListCriteria`](../backend/src/main/java/com/pawelec97/catalog/product/repository/ProductListCriteria.java) | odczytuje i sprawdza parametry listy (filtry, fraza, sortowanie, strona) | jw. |
| [`ProductController`](../backend/src/main/java/com/pawelec97/catalog/product/web/ProductController.java), [`ProductListController`](../backend/src/main/java/com/pawelec97/catalog/product/web/ProductListController.java) | API formularza (odczyt, dodanie, edycja) i listy |  |
| [`ProductMapper`](../backend/src/main/java/com/pawelec97/catalog/product/web/mapper/ProductMapper.java), [`AttributeValueMapper`](../backend/src/main/java/com/pawelec97/catalog/product/web/mapper/AttributeValueMapper.java) | MapStruct: żądanie → komenda, odczyt → odpowiedź; wartość atrybutu JSON ↔ domena (liczba jako tekst) |  |
| [`web/dto/`](../backend/src/main/java/com/pawelec97/catalog/product/web/dto) | żądania i odpowiedzi API produktu, w tym `AttributeValueDto` używane też przez zmianę masową |  |

### `category`: drzewo kategorii

| Plik | Co robi | Więcej |
|---|---|---|
| [`Category`](../backend/src/main/java/com/pawelec97/catalog/category/domain/Category.java) | encja kategorii ze ścieżką `path` | [drzewo kategorii](architektura.md#drzewo-kategorii-jako-materialized-path) |
| [`JdbcEffectiveAttributeRepository`](../backend/src/main/java/com/pawelec97/catalog/category/repository/JdbcEffectiveAttributeRepository.java) | atrybuty kategorii razem z odziedziczonymi, jednym zapytaniem | [atrybuty dziedziczone](architektura.md#atrybuty-dziedziczone-liczone-zapytaniem) |
| [`CategoryService`](../backend/src/main/java/com/pawelec97/catalog/category/service/CategoryService.java), [`CategoryServiceImpl`](../backend/src/main/java/com/pawelec97/catalog/category/service/CategoryServiceImpl.java) | lista kategorii i pola formularza pogrupowane według kategorii pochodzenia |  |
| [`CategoryController`](../backend/src/main/java/com/pawelec97/catalog/category/web/CategoryController.java) | API: lista kategorii i pola formularza dla kategorii |  |

### `attribute`: definicje atrybutów

| Plik | Co robi | Więcej |
|---|---|---|
| [`Attribute`](../backend/src/main/java/com/pawelec97/catalog/attribute/domain/Attribute.java), [`AttributeType`](../backend/src/main/java/com/pawelec97/catalog/attribute/domain/AttributeType.java) | encja atrybutu i jego typ (tekst, liczba, tak/nie, słownik) | [model danych](architektura.md#2-model-danych) |
| [`CategoryAttribute`](../backend/src/main/java/com/pawelec97/catalog/attribute/domain/CategoryAttribute.java) | przypisanie atrybutu do kategorii jako wymagany lub opcjonalny | jw. |
| [`AttributeService`](../backend/src/main/java/com/pawelec97/catalog/attribute/service/AttributeService.java), [`AttributeServiceImpl`](../backend/src/main/java/com/pawelec97/catalog/attribute/service/AttributeServiceImpl.java) | lista atrybutów, podpowiedzi i dodawanie wartości słownika atrybutu | [dodawanie wartości](architektura.md#nowe-pozycje-dodawane-z-formularza) |
| [`AttributeController`](../backend/src/main/java/com/pawelec97/catalog/attribute/web/AttributeController.java) | API atrybutów i wartości ich słowników | jw. |

### `dictionary`: słowniki

| Plik | Co robi | Więcej |
|---|---|---|
| [`Dictionary`](../backend/src/main/java/com/pawelec97/catalog/dictionary/domain/Dictionary.java), [`DictionaryValue`](../backend/src/main/java/com/pawelec97/catalog/dictionary/domain/DictionaryValue.java) | encje słownika i jego wartości | [słownik wspólny](architektura.md#2-model-danych) |
| [`DictionaryNormalizer`](../backend/src/main/java/com/pawelec97/catalog/dictionary/domain/DictionaryNormalizer.java) | sprowadza wartość do jednej postaci (wielkość liter, spacje), po której wykrywane są duplikaty | [dodawanie wartości](architektura.md#nowe-pozycje-dodawane-z-formularza) |
| [`DictionaryValueRepository`](../backend/src/main/java/com/pawelec97/catalog/dictionary/repository/DictionaryValueRepository.java), [`DictionaryValueQueriesImpl`](../backend/src/main/java/com/pawelec97/catalog/dictionary/repository/DictionaryValueQueriesImpl.java) | Spring Data JPA plus zapytania SQL: podpowiedzi `LIKE` i `INSERT … ON CONFLICT` | jw. |
| [`DictionaryService`](../backend/src/main/java/com/pawelec97/catalog/dictionary/service/DictionaryService.java), [`DictionaryServiceImpl`](../backend/src/main/java/com/pawelec97/catalog/dictionary/service/DictionaryServiceImpl.java) | dodaje wartość albo zwraca istniejącą, także przy dwóch dodaniach w tej samej chwili | jw. |

### `bulk`: zmiana masowa

| Plik | Co robi | Więcej |
|---|---|---|
| [`BulkJobController`](../backend/src/main/java/com/pawelec97/catalog/bulk/web/BulkJobController.java) | API: zlecenie operacji, jej status z raportem, ostatnie operacje | [zmiana masowa](architektura.md#6-zmiana-masowa) |
| [`BulkJobService`](../backend/src/main/java/com/pawelec97/catalog/bulk/service/BulkJobService.java), [`BulkJobServiceImpl`](../backend/src/main/java/com/pawelec97/catalog/bulk/service/BulkJobServiceImpl.java) | przyjmuje zlecenie: sprawdza je i zapisuje listę produktów, których dotyczy; odczyt raportu | [lista ustalona na starcie](architektura.md#produkty-ustalone-na-starcie-operacji) |
| [`BulkJobWorker`](../backend/src/main/java/com/pawelec97/catalog/bulk/service/BulkJobWorker.java) | proces w tle: bierze oczekującą operację, przetwarza produkty partiami i zapisuje postęp | [zadanie w tabeli](architektura.md#zadanie-zapisane-w-tabeli) |
| [`BulkProductUpdater`](../backend/src/main/java/com/pawelec97/catalog/bulk/service/BulkProductUpdater.java) | zmienia jeden produkt przez `ProductService.save` i zamienia wynik na powód w raporcie | [każdy produkt osobno](architektura.md#zapis-po-jednym-produkcie-tym-samym-kodem-co-formularz) |
| [`JdbcBulkJobRepository`](../backend/src/main/java/com/pawelec97/catalog/bulk/repository/JdbcBulkJobRepository.java) | SQL operacji: przyjęcie, podjęcie (`SKIP LOCKED`), wyniki partii, raport z powodami |  |
| [`domain/`](../backend/src/main/java/com/pawelec97/catalog/bulk/domain) | status operacji, zmiana do wykonania, wynik dla produktu |  |
| [`BulkJobMapper`](../backend/src/main/java/com/pawelec97/catalog/bulk/web/mapper/BulkJobMapper.java) | MapStruct: żądanie → komenda, raport → odpowiedź |  |

### `generator`: dane testowe

| Plik | Co robi |
|---|---|
| [`V2__GenerateData`](../backend/src/main/java/com/pawelec97/catalog/generator/V2__GenerateData.java) | migracja Flyway, która ładuje wszystkie dane; korzysta z pozostałych klas pakietu |
| [`CategoryTreeGenerator`](../backend/src/main/java/com/pawelec97/catalog/generator/CategoryTreeGenerator.java) | nierówne drzewo kategorii |
| [`AttributeGenerator`](../backend/src/main/java/com/pawelec97/catalog/generator/AttributeGenerator.java) | słowniki, atrybuty i ich przypisania do kategorii |
| [`ProductGenerator`](../backend/src/main/java/com/pawelec97/catalog/generator/ProductGenerator.java) | produkty i ich wartości; ten sam id zawsze daje ten sam produkt |
| [`NameGenerator`](../backend/src/main/java/com/pawelec97/catalog/generator/NameGenerator.java) | nazwy kategorii, marek i produktów, które wyglądają jak w sklepie |
| [`ZipfSampler`](../backend/src/main/java/com/pawelec97/catalog/generator/ZipfSampler.java) | losowanie, w którym kilka wartości występuje bardzo często, a większość rzadko |
| [`CopyWriter`](../backend/src/main/java/com/pawelec97/catalog/generator/CopyWriter.java) | wysyła wiersze do bazy poleceniem `COPY` bez trzymania ich w pamięci |
| [`GeneratorProperties`](../backend/src/main/java/com/pawelec97/catalog/generator/GeneratorProperties.java) | rozmiar danych i ziarno losowania z `application.yml` |

Decyzje: [generator danych](architektura.md#7-generator-danych).

### `common`: walidacja i konflikty w API

[`ApiExceptionHandler`](../backend/src/main/java/com/pawelec97/catalog/common/web/ApiExceptionHandler.java) zamienia wyjątki na odpowiedzi w formacie ProblemDetail
(`application/problem+json`):
- [`ValidationException`](../backend/src/main/java/com/pawelec97/catalog/common/ValidationException.java) (błędy zapisu, parametrów listy i zlecenia zmiany
  masowej): `400` z mapą `errors` (pole → kod błędu), którą frontend pokazuje przy polach;
- [`NotFoundException`](../backend/src/main/java/com/pawelec97/catalog/common/NotFoundException.java): `404`;
- zapis starszej wersji produktu: `409`.

[`SqlLike`](../backend/src/main/java/com/pawelec97/catalog/common/SqlLike.java) buduje wzorce `LIKE` z tekstu użytkownika (znaki `%` i `_` dosłownie).

[`CatalogApplication`](../backend/src/main/java/com/pawelec97/catalog/CatalogApplication.java) uruchamia aplikację i włącza harmonogram zadań, na którym
działa proces zmiany masowej.

---

## Baza danych

Schemat zmieniają tylko migracje Flyway. Hibernate jedynie sprawdza, czy encje pasują do schematu.

| Migracja | Co robi |
|---|---|
| [`V1__schema.sql`](../backend/src/main/resources/db/migration/V1__schema.sql) | tabele, klucze obce i ograniczenia `CHECK`, m.in. regułę produktu aktywnego |
| [`V2__GenerateData`](../backend/src/main/java/com/pawelec97/catalog/generator/V2__GenerateData.java) | ładowanie danych; to klasa Java, więc jest w pakiecie `generator`, a nie w katalogu migracji |
| [`V3__indexes.sql`](../backend/src/main/resources/db/migration/V3__indexes.sql) | indeksy filtra słownikowego i kategorii, tworzone po załadowaniu danych, oraz `ANALYZE` |
| [`V4__list_indexes.sql`](../backend/src/main/resources/db/migration/V4__list_indexes.sql) | indeksy listy: wyszukiwanie fragmentu nazwy (`pg_trgm`) i sortowanie |
| [`V5__bulk_jobs.sql`](../backend/src/main/resources/db/migration/V5__bulk_jobs.sql) | tabele zmiany masowej |

Skrypt pomiarów zapytań listy: [`docs/context/explain/002-list.sql`](context/explain/002-list.sql).

---

## Konfiguracja

[`application.yml`](../backend/src/main/resources/application.yml) ma wartości do uruchomienia lokalnego. W docker compose adres bazy
nadpisują zmienne `SPRING_DATASOURCE_*` z [`docker-compose.yml`](../docker-compose.yml).

| Ustawienie | Po co |
|---|---|
| `catalog.generator.*` | rozmiar danych (produkty, kategorie, atrybuty, wartości słownika) i ziarno losowania; po zmianie trzeba `docker compose down -v` |
| `catalog.bulk.poller-enabled` | włącza proces zmiany masowej w tle; testy go wyłączają i wywołują przetwarzanie same, żeby wynik był powtarzalny |
| `spring.task.scheduling.shutdown.*` | przy zamykaniu aplikacji proces zmiany masowej kończy bieżący produkt i zapisuje wyniki |
| `spring.jpa.hibernate.ddl-auto: validate` | schemat należy do Flyway, Hibernate go tylko sprawdza |
| `management.*`, `springdoc.*` | `/api/actuator/health` oraz Swagger UI pod `/api` |

---

## API

Pełna specyfikacja jest w Swagger UI: http://localhost:3000/api/swagger-ui.html.

| Endpoint | Po co | Kto używa |
|---|---|---|
| `GET /api/products` | lista z filtrami, wyszukiwaniem, sortowaniem i stronicowaniem | lista |
| `GET /api/products/{id}` | produkt do formularza | formularz |
| `POST /api/products`, `PUT /api/products/{id}` | dodanie i edycja produktu; `PUT` wymaga numeru wersji | formularz |
| `GET /api/categories` | wszystkie kategorie z pełną ścieżką | filtr listy, formularz |
| `GET /api/categories/{id}/attributes` | pola formularza: atrybuty kategorii z odziedziczonymi | formularz |
| `GET /api/attributes` | atrybuty (z `?type=DICTIONARY` tylko słownikowe) | filtr listy, zmiana masowa |
| `GET /api/attributes/{id}/values` | podpowiedzi wartości słownika | filtr listy, formularz, zmiana masowa |
| `GET /api/attributes/{id}/values/{valueId}` | jedna wartość słownika | lista |
| `POST /api/attributes/{id}/values` | dodanie wartości do słownika | formularz |
| `POST /api/bulk-jobs` | zlecenie zmiany masowej, odpowiedź `202` z numerem operacji | zmiana masowa |
| `GET /api/bulk-jobs/{id}` | status, postęp i raport | strona operacji |
| `GET /api/bulk-jobs` | ostatnie operacje | menu „Ostatnie operacje” |

---

## Frontend

Kod jest w [`frontend/src/`](../frontend/src). Dane z API pobiera TanStack Query, formularz obsługuje React Hook Form
z walidacją zod, a komponenty pochodzą z biblioteki Mantine. Pliki są pogrupowane według ekranów.

| Ekran | Adres | Główny plik |
|---|---|---|
| Lista produktów | `/` | [`list/ProductListPage.tsx`](../frontend/src/list/ProductListPage.tsx) |
| Nowy produkt | `/products/new` | [`form/ProductFormPage.tsx`](../frontend/src/form/ProductFormPage.tsx) |
| Edycja produktu | `/products/:id` | jw. |
| Status zmiany masowej | `/bulk-jobs/:id` | [`bulk/BulkJobPage.tsx`](../frontend/src/bulk/BulkJobPage.tsx) |

### Wspólne

| Plik | Co robi |
|---|---|
| [`main.tsx`](../frontend/src/main.tsx) | adresy ekranów i konfiguracja TanStack Query (ponawianie zapytań, gdy backend jeszcze ładuje dane) |
| [`api.ts`](../frontend/src/api.ts) | typy odpowiedzi API i funkcje wysyłające zapytania |

### `list/`: lista produktów

| Plik | Co robi | Więcej |
|---|---|---|
| [`ProductListPage.tsx`](../frontend/src/list/ProductListPage.tsx) | tabela, filtry, stronicowanie, zaznaczanie produktów do zmiany masowej | [lista](architektura.md#4-lista-z-filtrami) |
| [`listParams.ts`](../frontend/src/list/listParams.ts) | zamiana stanu listy na parametry adresu i z powrotem | [stan w adresie](architektura.md#stan-listy-w-adresie-strony) |
| [`SearchBox.tsx`](../frontend/src/list/SearchBox.tsx) | pole wyszukiwania; wysyła frazę po krótkiej przerwie w pisaniu | |
| [`CategoryStatusFilters.tsx`](../frontend/src/list/CategoryStatusFilters.tsx) | filtr kategorii (lista ścieżek z wyszukiwaniem) i statusu | |
| [`DictionaryFilter.tsx`](../frontend/src/list/DictionaryFilter.tsx) | filtr „atrybut = wartość ze słownika” z podpowiedziami | |
| [`SortableTh.tsx`](../frontend/src/list/SortableTh.tsx) | nagłówek kolumny z sortowaniem | |

### `form/`: formularz produktu

| Plik | Co robi | Więcej |
|---|---|---|
| [`ProductFormPage.tsx`](../frontend/src/form/ProductFormPage.tsx) | formularz: pola, zmiana kategorii, zapis, obsługa konfliktu `409` | [formularz](architektura.md#5-formularz-produktu) |
| [`AttributeField.tsx`](../frontend/src/form/AttributeField.tsx) | pole jednego atrybutu według jego typu, w tym pole słownikowe z dodawaniem wartości | |
| [`productForm.ts`](../frontend/src/form/productForm.ts) | reguły formularza bez interfejsu: kompletność, format liczb i EAN, budowa żądania, wartości znikające przy zmianie kategorii | [walidacja](architektura.md#walidacja) |

### `bulk/`: zmiana masowa

| Plik | Co robi | Więcej |
|---|---|---|
| [`BulkUpdateModal.tsx`](../frontend/src/bulk/BulkUpdateModal.tsx) | okno zmiany masowej: wybór atrybutu i wartości, podsumowanie, start | [zmiana masowa](architektura.md#6-zmiana-masowa) |
| [`BulkJobPage.tsx`](../frontend/src/bulk/BulkJobPage.tsx) | postęp operacji (odświeżany co 2 s) i raport | |
| [`bulk.ts`](../frontend/src/bulk/bulk.ts) | polskie etykiety statusów i powodów pominięcia | |

---

## Testy

| Plik | Co sprawdza |
|---|---|
| [`GeneratedDataInvariantsIT`](../backend/src/test/java/com/pawelec97/catalog/generator/GeneratedDataInvariantsIT.java) | reguły na całych wygenerowanych danych |
| [`ProductServiceIT`](../backend/src/test/java/com/pawelec97/catalog/product/service/ProductServiceIT.java) | zapis produktu i regułę produktu aktywnego |
| [`ProductApiIT`](../backend/src/test/java/com/pawelec97/catalog/product/web/ProductApiIT.java) | API formularza, zmianę kategorii, konflikt `409`, dwa zapisy w tej samej chwili |
| [`ProductListRepositoryIT`](../backend/src/test/java/com/pawelec97/catalog/product/repository/ProductListRepositoryIT.java) | filtry, sortowanie i stronicowanie listy |
| [`AttributeValueRulesTest`](../backend/src/test/java/com/pawelec97/catalog/product/domain/AttributeValueRulesTest.java), [`Ean13Test`](../backend/src/test/java/com/pawelec97/catalog/product/domain/Ean13Test.java) | regułę „wypełniony” i EAN |
| [`DictionaryNormalizerTest`](../backend/src/test/java/com/pawelec97/catalog/dictionary/domain/DictionaryNormalizerTest.java), [`DictionaryServiceIT`](../backend/src/test/java/com/pawelec97/catalog/dictionary/service/DictionaryServiceIT.java) | normalizację i równoczesne dodawanie wartości słownika |
| [`AttributeServiceIT`](../backend/src/test/java/com/pawelec97/catalog/attribute/service/AttributeServiceIT.java) | podpowiedzi wartości słownika |
| [`BulkJobIT`](../backend/src/test/java/com/pawelec97/catalog/bulk/BulkJobIT.java) | zmianę masową, w tym konflikt z formularzem i restart |
| [`TestcontainersConfiguration`](../backend/src/test/java/com/pawelec97/catalog/TestcontainersConfiguration.java) | PostgreSQL 16 w kontenerze dla testów |
| [`listParams.test.ts`](../frontend/src/list/listParams.test.ts), [`productForm.test.ts`](../frontend/src/form/productForm.test.ts) | Vitest: parametry listy i reguły formularza |

Jakie ryzyka pokrywają testy: [architektura → testy](architektura.md#8-testy).

---

## Uruchamianie i pliki pomocnicze

| Plik lub katalog | Co to jest |
|---|---|
| [`docker-compose.yml`](../docker-compose.yml) | baza, backend i frontend |
| [`frontend/nginx.conf`](../frontend/nginx.conf) | serwuje frontend i przekazuje `/api` do backendu |
| [`.run/`](../.run) | konfiguracje uruchomienia dla IntelliJ |
| [`specs/`](../specs) | specyfikacje, plany i zadania części 001–004 |
| [`docs/context/`](context) | materiały robocze: treść zadania, decyzje, notatki z pomiarów |
| `.specify/`, `.claude/skills/` | narzędzie Spec Kit, nie kod rozwiązania ([praca z AI](praca-z-ai.md)) |
