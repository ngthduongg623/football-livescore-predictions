-- Guard against in-flight requests, including a correction followed by a reversal.
ALTER TABLE fixture ADD COLUMN detail_revision bigint NOT NULL DEFAULT 0;

CREATE FUNCTION advance_fixture_revision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.detail_revision := OLD.detail_revision + 1;
    RETURN NEW;
END;
$$;

CREATE TRIGGER fixture_revision BEFORE UPDATE ON fixture
    FOR EACH ROW WHEN (
        (OLD.home_id,OLD.away_id,OLD.season_id,OLD.stage_id)
        IS DISTINCT FROM (NEW.home_id,NEW.away_id,NEW.season_id,NEW.stage_id)
        OR (OLD.status='FINISHED' AND (
            NEW.status<>'FINISHED' OR
            (OLD.home_goals,OLD.away_goals,OLD.home_pen,OLD.away_pen)
            IS DISTINCT FROM (NEW.home_goals,NEW.away_goals,NEW.home_pen,NEW.away_pen)
        ))
    ) EXECUTE FUNCTION advance_fixture_revision();

CREATE OR REPLACE TRIGGER fixture_context_changed AFTER UPDATE ON fixture
    FOR EACH ROW WHEN (OLD.detail_revision<>NEW.detail_revision)
    EXECUTE FUNCTION invalidate_fixture_details();
