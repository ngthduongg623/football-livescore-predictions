-- Only loaded by the production Flyway connection.
DO $grants$
DECLARE
    ns text := current_schema();
    app text := 'football_' || ns || '_web';
    obj text;
BEGIN
    IF ns NOT IN ('public','free_archive') OR current_user <> 'football_' || ns || '_flyway' THEN
        RAISE EXCEPTION 'Unexpected migration identity';
    END IF;
    FOREACH obj IN ARRAY ARRAY['user_account','login_session','auth_limit','mail_job','mail_challenge',
                                'favorite_team','favorite_fixture'] LOOP
        EXECUTE format('GRANT SELECT,INSERT,UPDATE,DELETE ON %I.%I TO %I',ns,obj,app);
    END LOOP;
    EXECUTE format('GRANT SELECT ON %I.provider_batch, %I.season_evidence TO %I',ns,ns,app);
    IF ns='free_archive' THEN
        EXECUTE format('GRANT INSERT ON %I.fixture_kickoff_history TO %I',ns,app);
    ELSE
        EXECUTE format('GRANT SELECT ON %I.team_source, %I.player_source TO %I',ns,ns,app);
        EXECUTE format('REVOKE ALL ON %I.request_budget FROM %I',ns,app);
    END IF;
    FOREACH obj IN ARRAY ARRAY['league','team','season','stage','participation','fixture','player',
        'import_run','import_page','publication','table_snapshot','table_row','player_season_team',
        'sync_cursor','match_event','match_stats'] LOOP
        EXECUTE format('GRANT SELECT ON %I.%I TO %I',ns,obj,app);
        -- Free imports the read-only archive on startup in the same process.
        IF ns='free_archive' AND obj NOT IN ('player_season_team','sync_cursor') THEN
            EXECUTE format('GRANT INSERT,UPDATE ON %I.%I TO %I',ns,obj,app);
            IF obj IN ('import_page','match_event','match_stats') THEN
                EXECUTE format('GRANT DELETE ON %I.%I TO %I',ns,obj,app);
            END IF;
        END IF;
    END LOOP;
END
$grants$;
