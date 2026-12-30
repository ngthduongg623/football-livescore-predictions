-- Preserve the original owner columns and all inbound favorite FKs.
CREATE TABLE league_source (
    provider text NOT NULL CHECK (btrim(provider) <> ''),
    external_id bigint NOT NULL,
    internal_id bigint NOT NULL REFERENCES league(id),
    evidence text NOT NULL CHECK (btrim(evidence) <> ''),
    verified_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (provider, external_id),
    UNIQUE (provider, internal_id)
);
INSERT INTO league_source(provider,external_id,internal_id,evidence)
SELECT provider,external_id,id,'V11 league' FROM league;

CREATE TABLE team_source (
    provider text NOT NULL CHECK (btrim(provider) <> ''),
    external_id bigint NOT NULL,
    internal_id bigint NOT NULL REFERENCES team(id),
    evidence text NOT NULL CHECK (btrim(evidence) <> ''),
    verified_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (provider, external_id),
    UNIQUE (provider, internal_id)
);
INSERT INTO team_source(provider,external_id,internal_id,evidence)
SELECT provider,external_id,id,'V11 team' FROM team;

CREATE TABLE fixture_source (
    provider text NOT NULL CHECK (btrim(provider) <> ''),
    external_id bigint NOT NULL,
    internal_id bigint NOT NULL REFERENCES fixture(id),
    evidence text NOT NULL CHECK (btrim(evidence) <> ''),
    verified_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (provider, external_id),
    UNIQUE (provider, internal_id)
);
INSERT INTO fixture_source(provider,external_id,internal_id,evidence)
SELECT provider,external_id,id,'V11 fixture' FROM fixture;

CREATE TABLE player_source (
    provider text NOT NULL CHECK (btrim(provider) <> ''),
    external_id bigint NOT NULL,
    internal_id bigint NOT NULL REFERENCES player(id),
    evidence text NOT NULL CHECK (btrim(evidence) <> ''),
    verified_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (provider, external_id),
    UNIQUE (provider, internal_id)
);
INSERT INTO player_source(provider,external_id,internal_id,evidence)
SELECT provider,external_id,id,'V11 player' FROM player;

CREATE TABLE club_alias (
    provider text NOT NULL,
    season_id bigint NOT NULL,
    league_label text NOT NULL CHECK (btrim(league_label) <> ''),
    club_label text NOT NULL CHECK (btrim(club_label) <> ''),
    team_id bigint NOT NULL,
    evidence text NOT NULL CHECK (btrim(evidence) <> ''),
    PRIMARY KEY (provider,season_id,league_label,club_label),
    FOREIGN KEY (season_id,team_id) REFERENCES participation
);

CREATE TABLE season_evidence (
    league_id bigint REFERENCES league,
    start_year integer,
    starts_on date NOT NULL,
    ends_on date NOT NULL CHECK (ends_on >= starts_on),
    zone text NOT NULL CHECK (btrim(zone) <> ''),
    source_url text NOT NULL CHECK (source_url LIKE 'https://%'),
    verified_at timestamptz NOT NULL,
    confirmed_ranges tstzmultirange NOT NULL DEFAULT '{}',
    PRIMARY KEY (league_id,start_year)
);

CREATE TABLE request_budget (
    provider text NOT NULL,
    quota_window text NOT NULL,
    used integer NOT NULL DEFAULT 0 CHECK (used >= 0),
    remaining integer CHECK (remaining >= 0),
    retry_after timestamptz,
    request_times timestamptz[] NOT NULL DEFAULT '{}',
    observed_at timestamptz,
    PRIMARY KEY (provider,quota_window)
);

ALTER TABLE sync_cursor ADD COLUMN work_id text, ADD COLUMN data_at timestamptz, ADD COLUMN error_code text;

CREATE TABLE provider_batch (
    batch_id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider text NOT NULL,
    previous_batch_id uuid REFERENCES provider_batch,
    status text NOT NULL CHECK (status IN ('PREPARING','VERIFIED','FAILED','ACTIVE','SUPERSEDED','ROLLED_BACK')),
    coverage_run_id uuid,
    activated_at timestamptz,
    CHECK (previous_batch_id IS DISTINCT FROM batch_id),
    CHECK (provider <> 'highlightly' OR status IN ('PREPARING','FAILED') OR coverage_run_id IS NOT NULL),
    CHECK ((status IN ('ACTIVE','SUPERSEDED','ROLLED_BACK')) = (activated_at IS NOT NULL))
);
CREATE UNIQUE INDEX one_active_provider ON provider_batch(status) WHERE status='ACTIVE';
INSERT INTO provider_batch(provider,status,activated_at)
SELECT 'api-football','ACTIVE',now() WHERE EXISTS(SELECT 1 FROM league WHERE provider='api-football');

-- import_page remains the staging store. Associate prepared scopes with their batch.
ALTER TABLE import_run ADD COLUMN batch_id uuid REFERENCES provider_batch;

CREATE TABLE fixture_kickoff_history (
    fixture_id bigint REFERENCES fixture,
    kickoff_at timestamptz,
    PRIMARY KEY (fixture_id,kickoff_at)
);
INSERT INTO fixture_kickoff_history SELECT id,kickoff_at FROM fixture WHERE kickoff_at IS NOT NULL;

CREATE FUNCTION remember_kickoff() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO fixture_kickoff_history VALUES(NEW.id, NEW.kickoff_at) ON CONFLICT DO NOTHING;
    RETURN NEW;
END;
$$;
CREATE TRIGGER remember_fixture_time AFTER INSERT OR UPDATE OF kickoff_at ON fixture
    FOR EACH ROW WHEN (NEW.kickoff_at IS NOT NULL) EXECUTE FUNCTION remember_kickoff();

CREATE OR REPLACE FUNCTION invalidate_fixture_details() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    DELETE FROM match_event WHERE fixture_id=OLD.id;
    DELETE FROM match_stats WHERE fixture_id=OLD.id;
    DELETE FROM publication WHERE scope='details:'||OLD.id
        AND provider IN (OLD.provider, (SELECT provider FROM provider_batch WHERE status='ACTIVE'));
    RETURN NEW;
END;
$$;
