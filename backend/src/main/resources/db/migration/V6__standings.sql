CREATE TABLE table_snapshot (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    stage_id bigint NOT NULL REFERENCES stage,
    published_at timestamptz NOT NULL,
    confirmed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    import_id bigint NOT NULL UNIQUE REFERENCES import_run
);
CREATE INDEX latest_table ON table_snapshot(stage_id, published_at DESC, id DESC);

CREATE TABLE table_row (
    snapshot_id bigint REFERENCES table_snapshot ON DELETE CASCADE,
    team_id bigint REFERENCES team,
    rank integer NOT NULL CHECK (rank > 0),
    played integer NOT NULL CHECK (played >= 0),
    won integer NOT NULL CHECK (won >= 0),
    drawn integer NOT NULL CHECK (drawn >= 0),
    lost integer NOT NULL CHECK (lost >= 0),
    goals_for integer NOT NULL CHECK (goals_for >= 0),
    goals_against integer NOT NULL CHECK (goals_against >= 0),
    goal_difference integer NOT NULL,
    points integer NOT NULL,
    PRIMARY KEY (snapshot_id, team_id),
    UNIQUE (snapshot_id, rank),
    CHECK (played = won + drawn + lost),
    CHECK (goal_difference = goals_for - goals_against)
);

CREATE FUNCTION check_table_participant() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM table_snapshot t JOIN stage g ON g.id=t.stage_id
        JOIN participation p ON p.season_id=g.season_id
        WHERE t.id=NEW.snapshot_id AND g.has_table AND p.team_id=NEW.team_id
    ) THEN
        RAISE EXCEPTION 'Invalid table participant' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER table_participant BEFORE INSERT OR UPDATE ON table_row
    FOR EACH ROW EXECUTE FUNCTION check_table_participant();
