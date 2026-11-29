-- Zmiana masowa (spec 004, data-model.md): job w tabeli zamiast kolejki (decyzje 8, 8b).
-- bulk_job: definicja operacji, status i liczniki; bulk_job_item: snapshot produktów ustalony przy starcie
-- i wynik każdego z nich. Raport liczony z bulk_job_item (GROUP BY), bez listy wszystkich pozycji.
CREATE SEQUENCE bulk_job_seq;

CREATE TABLE bulk_job (
    id            bigint        PRIMARY KEY,
    status        varchar(12)   NOT NULL
        CHECK (status IN ('PENDING', 'RUNNING', 'DONE', 'INTERRUPTED')),
    attribute_id  bigint        NOT NULL REFERENCES attribute (id),
    clear_value   boolean       NOT NULL,
    -- Ustawiana wartość w tych samych kolumnach co product_attribute_value.
    value_text    varchar(1000),
    value_num     numeric(19, 4),
    value_bool    boolean,
    dict_value_id bigint        REFERENCES dictionary_value (id),
    selection     varchar(8)    NOT NULL CHECK (selection IN ('MANUAL', 'FILTER')),
    filter_query  varchar(2000),
    total         integer       NOT NULL,
    processed     integer       NOT NULL DEFAULT 0,
    changed       integer       NOT NULL DEFAULT 0,
    skipped       integer       NOT NULL DEFAULT 0,
    failed        integer       NOT NULL DEFAULT 0,
    created_at    timestamptz   NOT NULL,
    started_at    timestamptz,
    finished_at   timestamptz,
    -- „Wyczyść” bez wartości; inaczej dokładnie jedna wartość.
    CONSTRAINT ck_bulk_job_value CHECK (
        num_nonnulls(value_text, value_num, value_bool, dict_value_id) = CASE WHEN clear_value THEN 0 ELSE 1 END),
    CONSTRAINT ck_bulk_job_counters CHECK (processed = changed + skipped + failed AND processed <= total)
);

CREATE TABLE bulk_job_item (
    job_id     bigint      NOT NULL REFERENCES bulk_job (id) ON DELETE CASCADE,
    product_id bigint      NOT NULL REFERENCES product (id) ON DELETE CASCADE,
    result     varchar(8)  CHECK (result IN ('CHANGED', 'SKIPPED', 'FAILED')),
    reason     varchar(40),
    PRIMARY KEY (job_id, product_id)
);

-- Raport (GROUP BY result, reason) i kolejna partia (result IS NULL) po jednym indeksie.
CREATE INDEX ix_bulk_job_item_result ON bulk_job_item (job_id, result, reason);
