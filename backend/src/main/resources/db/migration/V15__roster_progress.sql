-- Private staging. Public reads only see a complete players:<season> publication.
CREATE TABLE roster_work (
    season_id bigint PRIMARY KEY REFERENCES season,
    catalog_id bigint NOT NULL REFERENCES import_run,
    proof jsonb NOT NULL
);
CREATE TABLE roster_checkpoint (
    season_id bigint REFERENCES roster_work ON DELETE CASCADE,
    external_id bigint NOT NULL,
    profile jsonb NOT NULL,
    statistics jsonb,
    fetched_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY(season_id,external_id)
);
CREATE TABLE roster_evidence (
    import_id bigint PRIMARY KEY REFERENCES import_run,
    registration jsonb NOT NULL
);
