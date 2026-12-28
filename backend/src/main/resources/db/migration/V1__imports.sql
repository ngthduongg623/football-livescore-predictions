CREATE TABLE import_run (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider text NOT NULL,
    scope text NOT NULL,
    generation bigint NOT NULL CHECK (generation > 0),
    started_at timestamptz NOT NULL DEFAULT now(),
    lease_until timestamptz NOT NULL,
    completed_at timestamptz,
    status text NOT NULL CHECK (status IN ('RUNNING','FAILED','SUCCEEDED')),
    page_cursor integer NOT NULL DEFAULT 0,
    total_pages integer,
    error_code text,
    UNIQUE (provider, scope, generation)
);
CREATE UNIQUE INDEX one_active_run ON import_run(provider, scope) WHERE status='RUNNING';

CREATE TABLE import_page (
    import_id bigint REFERENCES import_run,
    page integer CHECK (page > 0),
    payload jsonb NOT NULL,
    fetched_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (import_id, page)
);

CREATE TABLE publication (
    provider text NOT NULL,
    scope text NOT NULL,
    import_id bigint NOT NULL REFERENCES import_run,
    fetched_at timestamptz NOT NULL,
    source_updated_at timestamptz,
    confirmed_at timestamptz NOT NULL,
    PRIMARY KEY (provider, scope)
);
