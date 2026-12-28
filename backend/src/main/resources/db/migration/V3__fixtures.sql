CREATE TABLE fixture (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider text NOT NULL,
    external_id bigint NOT NULL,
    season_id bigint NOT NULL,
    stage_id bigint NOT NULL,
    round text,
    home_id bigint NOT NULL,
    away_id bigint NOT NULL,
    kickoff_at timestamptz,
    scheduled_date date,
    schedule_zone text,
    status text NOT NULL CHECK (status IN (
        'SCHEDULED','POSTPONED','CANCELLED','FIRST_HALF','HALF_TIME','SECOND_HALF',
        'EXTRA_TIME','PENALTIES','SUSPENDED','FINISHED'
    )),
    home_goals integer CHECK (home_goals >= 0),
    away_goals integer CHECK (away_goals >= 0),
    home_pen integer CHECK (home_pen >= 0),
    away_pen integer CHECK (away_pen >= 0),
    finished_at timestamptz,
    UNIQUE (provider, external_id),
    FOREIGN KEY (season_id, stage_id) REFERENCES stage(season_id, id),
    FOREIGN KEY (season_id, home_id) REFERENCES participation,
    FOREIGN KEY (season_id, away_id) REFERENCES participation,
    CHECK (home_id <> away_id),
    CHECK (kickoff_at IS NOT NULL OR scheduled_date IS NOT NULL),
    CHECK ((home_goals IS NULL) = (away_goals IS NULL)),
    CHECK ((home_pen IS NULL) = (away_pen IS NULL))
);
CREATE INDEX fixture_schedule ON fixture(kickoff_at, season_id);
CREATE INDEX fixture_pending ON fixture(scheduled_date, season_id) WHERE kickoff_at IS NULL;
CREATE INDEX fixture_home ON fixture(season_id, home_id, kickoff_at);
CREATE INDEX fixture_away ON fixture(season_id, away_id, kickoff_at);
