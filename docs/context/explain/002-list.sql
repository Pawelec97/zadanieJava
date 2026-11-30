-- EXPLAIN ANALYZE zapytań listy (spec 002, research R8, SC-001–SC-003, SC-006).
-- Kształt SQL identyczny z JdbcProductListRepository + ProductFilterSql (strona + osobny licznik), parametry wstawione na sztywno
-- dla pełnych danych z ziarnem 42: kategoria 2 = największa główna (69 884 produkty),
-- atrybut 30 / wartość 49251 = najpopularniejsza para (23 068), atrybut 5 / wartość 211 = 1 produkt,
-- atrybut 5 = słownik „Producent” (25 000 wartości).
--
-- Uruchomienie (WSL): docker compose exec -T db psql -U catalog -d catalog < docs/context/explain/002-list.sql
-- Plik uruchamiany dwa razy pod rząd — liczy się drugi przebieg (rozgrzany cache), jak przy normalnej pracy.

\pset pager off
\set page_sql 'SELECT p.id, p.name, p.ean, c.full_name_path, p.status, p.required_filled, p.required_total, p.modified_at FROM product p JOIN category c ON c.id = p.category_id'

\echo '### 1a. Brak filtrów — strona 1 (modified_at DESC)'
EXPLAIN (ANALYZE, BUFFERS) :page_sql ORDER BY p.modified_at DESC, p.id DESC LIMIT 50 OFFSET 0;
\echo '### 1b. Brak filtrów — licznik'
EXPLAIN (ANALYZE, BUFFERS) SELECT count(*) FROM product p;

\echo '### 2a. Największa kategoria główna (poddrzewo) — strona 1'
EXPLAIN (ANALYZE, BUFFERS) :page_sql WHERE p.category_id IN (SELECT id FROM category WHERE path LIKE '/2/%') ORDER BY p.modified_at DESC, p.id DESC LIMIT 50 OFFSET 0;
\echo '### 2b. Największa kategoria główna — licznik'
EXPLAIN (ANALYZE, BUFFERS) SELECT count(*) FROM product p WHERE p.category_id IN (SELECT id FROM category WHERE path LIKE '/2/%');

\echo '### 3a. Najpopularniejsza wartość słownika — strona 1'
EXPLAIN (ANALYZE, BUFFERS) :page_sql WHERE EXISTS (SELECT 1 FROM product_attribute_value v WHERE v.product_id = p.id AND v.attribute_id = 30 AND v.dict_value_id = 49251) ORDER BY p.modified_at DESC, p.id DESC LIMIT 50 OFFSET 0;
\echo '### 3b. Najpopularniejsza wartość słownika — licznik'
EXPLAIN (ANALYZE, BUFFERS) SELECT count(*) FROM product p WHERE EXISTS (SELECT 1 FROM product_attribute_value v WHERE v.product_id = p.id AND v.attribute_id = 30 AND v.dict_value_id = 49251);

\echo '### 4a. Rzadka wartość słownika (1 produkt) — strona 1'
EXPLAIN (ANALYZE, BUFFERS) :page_sql WHERE EXISTS (SELECT 1 FROM product_attribute_value v WHERE v.product_id = p.id AND v.attribute_id = 5 AND v.dict_value_id = 211) ORDER BY p.modified_at DESC, p.id DESC LIMIT 50 OFFSET 0;
\echo '### 4b. Rzadka wartość słownika — licznik'
EXPLAIN (ANALYZE, BUFFERS) SELECT count(*) FROM product p WHERE EXISTS (SELECT 1 FROM product_attribute_value v WHERE v.product_id = p.id AND v.attribute_id = 5 AND v.dict_value_id = 211);

\echo '### 5a. Fraza częsta „kar” — strona 1'
EXPLAIN (ANALYZE, BUFFERS) :page_sql WHERE p.name ILIKE '%kar%' ESCAPE '\' ORDER BY p.modified_at DESC, p.id DESC LIMIT 50 OFFSET 0;
\echo '### 5b. Fraza częsta „kar” — licznik'
EXPLAIN (ANALYZE, BUFFERS) SELECT count(*) FROM product p WHERE p.name ILIKE '%kar%' ESCAPE '\';
\echo '### 5c. Fraza rzadka „karomi” — strona 1'
EXPLAIN (ANALYZE, BUFFERS) :page_sql WHERE p.name ILIKE '%karomi%' ESCAPE '\' ORDER BY p.modified_at DESC, p.id DESC LIMIT 50 OFFSET 0;
\echo '### 5d. Fraza rzadka „karomi” — licznik'
EXPLAIN (ANALYZE, BUFFERS) SELECT count(*) FROM product p WHERE p.name ILIKE '%karomi%' ESCAPE '\';

\echo '### 6a. EAN dokładny — strona 1'
EXPLAIN (ANALYZE, BUFFERS) :page_sql WHERE p.ean = '7921227567899' ORDER BY p.modified_at DESC, p.id DESC LIMIT 50 OFFSET 0;
\echo '### 6b. Prefiks EAN (7 cyfr) — strona 1'
EXPLAIN (ANALYZE, BUFFERS) :page_sql WHERE p.ean >= '7921227' AND p.ean < '7921228' ORDER BY p.modified_at DESC, p.id DESC LIMIT 50 OFFSET 0;

\echo '### 7a. Kategoria + status + wartość — strona 1'
EXPLAIN (ANALYZE, BUFFERS) :page_sql WHERE p.category_id IN (SELECT id FROM category WHERE path LIKE '/2/%') AND p.status = 'DRAFT' AND EXISTS (SELECT 1 FROM product_attribute_value v WHERE v.product_id = p.id AND v.attribute_id = 30 AND v.dict_value_id = 49251) ORDER BY p.modified_at DESC, p.id DESC LIMIT 50 OFFSET 0;
\echo '### 7b. Kategoria + status + wartość — licznik'
EXPLAIN (ANALYZE, BUFFERS) SELECT count(*) FROM product p WHERE p.category_id IN (SELECT id FROM category WHERE path LIKE '/2/%') AND p.status = 'DRAFT' AND EXISTS (SELECT 1 FROM product_attribute_value v WHERE v.product_id = p.id AND v.attribute_id = 30 AND v.dict_value_id = 49251);

\echo '### 8a. Strona 100 — brak filtrów'
EXPLAIN (ANALYZE, BUFFERS) :page_sql ORDER BY p.modified_at DESC, p.id DESC LIMIT 50 OFFSET 4950;
\echo '### 8b. Strona 100 — największa kategoria, sortowanie po nazwie'
EXPLAIN (ANALYZE, BUFFERS) :page_sql WHERE p.category_id IN (SELECT id FROM category WHERE path LIKE '/2/%') ORDER BY p.name ASC, p.id ASC LIMIT 50 OFFSET 4950;
\echo '### 8c. Strona 100 — najpopularniejsza wartość, sortowanie po nazwie'
EXPLAIN (ANALYZE, BUFFERS) :page_sql WHERE EXISTS (SELECT 1 FROM product_attribute_value v WHERE v.product_id = p.id AND v.attribute_id = 30 AND v.dict_value_id = 49251) ORDER BY p.name ASC, p.id ASC LIMIT 50 OFFSET 4950;

\echo '### 9. Podpowiedzi — słownik 25 000 wartości, fraza „ka”'
EXPLAIN (ANALYZE, BUFFERS) SELECT id, value FROM dictionary_value WHERE dictionary_id = 1 AND normalized_value LIKE '%ka%' ESCAPE '\' ORDER BY (normalized_value LIKE 'ka%' ESCAPE '\') DESC, normalized_value, id LIMIT 20;
