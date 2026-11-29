-- Indeksy pod listę produktów (spec 002, data-model.md „Migracja V4”, research R2/R6).
-- Kolejne indeksy tylko po pomiarze EXPLAIN ANALYZE — jako osobne migracje perf.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Fragment nazwy w dowolnym miejscu: name ILIKE '%fraza%' (min. 3 znaki = jeden trigram).
CREATE INDEX ix_product_name_trgm ON product USING gin (name gin_trgm_ops);

-- Sortowanie z tiebreakerem id (konstytucja III) — skan indeksu w obu kierunkach, bez sortowania w pamięci.
CREATE INDEX ix_product_name_id ON product (name, id);
CREATE INDEX ix_product_modified_id ON product (modified_at, id);

ANALYZE product;
