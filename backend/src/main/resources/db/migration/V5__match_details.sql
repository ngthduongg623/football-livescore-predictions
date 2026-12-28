CREATE TABLE match_event (
    fixture_id bigint REFERENCES fixture ON DELETE CASCADE,
    event_key text NOT NULL,
    period text NOT NULL CHECK (period IN ('FIRST_HALF','SECOND_HALF','EXTRA_TIME','PENALTIES')),
    minute integer NOT NULL CHECK (minute >= 0),
    added_minute integer NOT NULL DEFAULT 0 CHECK (added_minute >= 0),
    ordinal integer NOT NULL CHECK (ordinal >= 0),
    kind text NOT NULL CHECK (kind IN ('GOAL','YELLOW_CARD','RED_CARD','SUBSTITUTION','VAR','MISSED_PENALTY')),
    team_id bigint NOT NULL REFERENCES team,
    player_id bigint REFERENCES player,
    related_player_id bigint REFERENCES player,
    revoked boolean NOT NULL DEFAULT false,
    PRIMARY KEY (fixture_id,event_key),
    UNIQUE (fixture_id,ordinal)
);

CREATE TABLE match_stats (
    fixture_id bigint REFERENCES fixture ON DELETE CASCADE,
    team_id bigint REFERENCES team,
    possession_pct integer CHECK (possession_pct BETWEEN 0 AND 100),
    shots integer CHECK (shots >= 0),
    shots_on_target integer CHECK (shots_on_target >= 0 AND shots_on_target <= shots),
    corners integer CHECK (corners >= 0),
    yellow_cards integer CHECK (yellow_cards >= 0),
    red_cards integer CHECK (red_cards >= 0),
    PRIMARY KEY (fixture_id,team_id)
);

CREATE FUNCTION check_match_team() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM fixture WHERE id=NEW.fixture_id AND NEW.team_id IN (home_id,away_id) FOR SHARE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Team outside fixture' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER event_participant BEFORE INSERT OR UPDATE ON match_event
    FOR EACH ROW EXECUTE FUNCTION check_match_team();
CREATE TRIGGER stats_participant BEFORE INSERT OR UPDATE ON match_stats
    FOR EACH ROW EXECUTE FUNCTION check_match_team();
