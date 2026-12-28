CREATE TABLE league (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider text NOT NULL,
    external_id bigint NOT NULL,
    name text NOT NULL,
    country text NOT NULL,
    UNIQUE (provider, external_id)
);

CREATE TABLE season (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    league_id bigint NOT NULL REFERENCES league,
    start_year integer NOT NULL,
    label text NOT NULL,
    starts_on date NOT NULL,
    ends_on date NOT NULL,
    is_current boolean NOT NULL DEFAULT false,
    coverage jsonb NOT NULL DEFAULT '{}',
    CHECK (starts_on <= ends_on),
    UNIQUE (league_id, start_year)
);
CREATE UNIQUE INDEX current_season ON season(league_id) WHERE is_current;

CREATE TABLE stage (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    season_id bigint NOT NULL REFERENCES season,
    name text NOT NULL,
    group_code text NOT NULL DEFAULT 'ALL',
    has_table boolean NOT NULL DEFAULT true,
    UNIQUE (season_id, name, group_code),
    UNIQUE (season_id, id)
);

CREATE TABLE team (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider text NOT NULL,
    external_id bigint NOT NULL,
    name text NOT NULL,
    UNIQUE (provider, external_id)
);

CREATE TABLE participation (
    season_id bigint REFERENCES season,
    team_id bigint REFERENCES team,
    PRIMARY KEY (season_id, team_id)
);
