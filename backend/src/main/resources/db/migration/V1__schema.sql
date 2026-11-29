-- Schemat katalogu: specs/001-data-model-and-generator/data-model.md
-- Sekwencje z INCREMENT BY 50 = allocationSize w encjach (Hibernate rezerwuje pulę 50 id).

CREATE SEQUENCE category_seq INCREMENT BY 50;
CREATE SEQUENCE dictionary_seq INCREMENT BY 50;
CREATE SEQUENCE dictionary_value_seq INCREMENT BY 50;
CREATE SEQUENCE attribute_seq INCREMENT BY 50;
CREATE SEQUENCE product_seq INCREMENT BY 50;
CREATE SEQUENCE product_attribute_value_seq INCREMENT BY 50;

-- Drzewo kategorii jako materialized path: '/1/5/23/'.
-- COLLATE "C" sprawia, że zwykły indeks B-tree (z UNIQUE) obsługuje filtr poddrzewa
-- path LIKE '/1/5/%' — bez osobnego indeksu text_pattern_ops.
CREATE TABLE category (
    id             bigint        PRIMARY KEY,
    parent_id      bigint        REFERENCES category (id),
    name           varchar(255)  NOT NULL CHECK (btrim(name) <> ''),
    path           varchar(1000) COLLATE "C" NOT NULL UNIQUE,
    full_name_path varchar(2000) NOT NULL,
    is_leaf        boolean       NOT NULL
);

CREATE TABLE dictionary (
    id   bigint       PRIMARY KEY,
    name varchar(255) NOT NULL UNIQUE
);

-- Unikalność po normalizacji (trim, zwinięte spacje, lower, NFC) liczonej w domenie.
CREATE TABLE dictionary_value (
    id               bigint       PRIMARY KEY,
    dictionary_id    bigint       NOT NULL REFERENCES dictionary (id),
    value            varchar(255) NOT NULL CHECK (btrim(value) <> ''),
    normalized_value varchar(255) NOT NULL,
    CONSTRAINT uq_dictionary_value_normalized UNIQUE (dictionary_id, normalized_value)
);

CREATE TABLE attribute (
    id            bigint       PRIMARY KEY,
    code          varchar(64)  NOT NULL UNIQUE,
    name          varchar(255) NOT NULL,
    type          varchar(16)  NOT NULL CHECK (type IN ('TEXT', 'NUMBER', 'BOOLEAN', 'DICTIONARY')),
    multi_value   boolean      NOT NULL,
    dictionary_id bigint       REFERENCES dictionary (id),
    CONSTRAINT ck_attribute_dictionary CHECK ((type = 'DICTIONARY') = (dictionary_id IS NOT NULL))
);

CREATE TABLE category_attribute (
    category_id  bigint  NOT NULL REFERENCES category (id),
    attribute_id bigint  NOT NULL REFERENCES attribute (id),
    required     boolean NOT NULL,
    PRIMARY KEY (category_id, attribute_id)
);

-- Kompletność i wersja w wierszu produktu: każda zmiana wartości aktualizuje ten wiersz,
-- więc @Version chroni też przed konfliktem na samych wartościach (konstytucja I).
CREATE TABLE product (
    id              bigint       PRIMARY KEY,
    ean             varchar(13)  NOT NULL UNIQUE CHECK (ean ~ '^[0-9]{13}$'),
    name            varchar(255) NOT NULL CHECK (btrim(name) <> ''),
    category_id     bigint       NOT NULL REFERENCES category (id),
    status          varchar(8)   NOT NULL CHECK (status IN ('DRAFT', 'ACTIVE')),
    version         bigint       NOT NULL DEFAULT 0,
    modified_at     timestamptz  NOT NULL,
    required_filled integer      NOT NULL CHECK (required_filled >= 0),
    required_total  integer      NOT NULL,
    CONSTRAINT ck_product_completeness CHECK (required_filled <= required_total),
    -- Druga linia obrony niezmiennika; źródłem prawdy i komunikatów jest domena.
    CONSTRAINT ck_product_active_complete CHECK (status <> 'ACTIVE' OR required_filled = required_total)
);

-- EAV z typowanymi kolumnami; wielowartościowe = wiele wierszy.
CREATE TABLE product_attribute_value (
    id            bigint        PRIMARY KEY,
    product_id    bigint        NOT NULL REFERENCES product (id) ON DELETE CASCADE,
    attribute_id  bigint        NOT NULL REFERENCES attribute (id),
    value_text    varchar(1000),
    value_num     numeric(19, 4),
    value_bool    boolean,
    dict_value_id bigint        REFERENCES dictionary_value (id),
    CONSTRAINT ck_pav_exactly_one_value
        CHECK (num_nonnulls(value_text, value_num, value_bool, dict_value_id) = 1)
);

-- Odczyt wartości produktu (formularz, zapis). Indeksy pod listę i filtr słownikowy — V3, po danych.
CREATE INDEX ix_pav_product_attribute ON product_attribute_value (product_id, attribute_id);
