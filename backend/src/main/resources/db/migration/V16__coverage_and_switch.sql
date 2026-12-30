-- Coverage schemas contain football data only. Web accounts have no grants on staging or snapshots.
CREATE TABLE coverage_generation (
    batch_id uuid PRIMARY KEY,
    base_version text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    state text NOT NULL CHECK (state IN ('OPEN','ACTIVE','ROLLED_BACK'))
);
CREATE TABLE coverage_run (
    run_id uuid PRIMARY KEY,
    batch_id uuid REFERENCES coverage_generation,
    report jsonb NOT NULL,
    stage_version text,
    consumed boolean NOT NULL DEFAULT false
);
CREATE TABLE highlightly_progress (
    batch_id uuid NOT NULL REFERENCES coverage_generation,
    path text NOT NULL,
    params jsonb NOT NULL,
    fetched_at timestamptz NOT NULL,
    payload jsonb NOT NULL,
    PRIMARY KEY(batch_id,path,params)
);
CREATE TABLE sync_due (
    batch_id uuid REFERENCES provider_batch,
    work text,
    checked_at timestamptz NOT NULL,
    PRIMARY KEY(batch_id,work)
);
