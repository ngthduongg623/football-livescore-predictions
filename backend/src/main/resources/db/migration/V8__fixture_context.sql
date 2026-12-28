-- Historical fixtures and published tables keep their participation foreign keys.
ALTER TABLE participation ADD COLUMN active boolean NOT NULL DEFAULT true;

CREATE TABLE sync_cursor (
    provider text PRIMARY KEY,
    next_scope text NOT NULL
);

CREATE FUNCTION invalidate_fixture_details() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    DELETE FROM match_event WHERE fixture_id=OLD.id;
    DELETE FROM match_stats WHERE fixture_id=OLD.id;
    DELETE FROM publication WHERE provider=OLD.provider AND scope='details:'||OLD.id;
    RETURN NEW;
END;
$$;

CREATE TRIGGER fixture_context_changed AFTER UPDATE ON fixture
    FOR EACH ROW WHEN (
        (OLD.home_id,OLD.away_id,OLD.season_id,OLD.stage_id)
        IS DISTINCT FROM (NEW.home_id,NEW.away_id,NEW.season_id,NEW.stage_id)
        OR (OLD.status='FINISHED' AND NEW.status<>'FINISHED')
    ) EXECUTE FUNCTION invalidate_fixture_details();
