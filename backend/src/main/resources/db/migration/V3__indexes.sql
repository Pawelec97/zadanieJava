-- Indeksy pomocnicze tworzone PO załadowaniu danych (V2) — budowa indeksu na gotowych danych
-- jest szybsza niż utrzymywanie go przy każdym wierszu COPY. Indeksy pod listę (pg_trgm,
-- sortowanie) — spec 002, po EXPLAIN ANALYZE.

-- Filtr „wszystkie produkty wydawnictwa X”: attribute_id + dict_value_id → product_id z samego indeksu.
CREATE INDEX ix_pav_attribute_dict_value_product
    ON product_attribute_value (attribute_id, dict_value_id, product_id)
    WHERE dict_value_id IS NOT NULL;

-- Produkty kategorii (filtr poddrzewa łączy category → product).
CREATE INDEX ix_product_category ON product (category_id);

-- Statystyki dla planera po imporcie (pitfalls A.7).
ANALYZE;
