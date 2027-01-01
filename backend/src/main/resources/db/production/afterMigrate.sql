-- Only loaded by the production Flyway connection.
DO $grants$
DECLARE
    ns text := current_schema();
    app text := 'football_' || ns || '_web';
    importer text := 'football_' || ns || '_import';
    sender text := 'football_' || ns || '_sender';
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
        EXECUTE format('REVOKE INSERT ON %I.fixture_kickoff_history FROM %I',ns,app);
    ELSE
        EXECUTE format('GRANT SELECT ON %I.team_source, %I.player_source TO %I',ns,ns,app);
        EXECUTE format('REVOKE ALL ON %I.request_budget FROM %I',ns,app);
    END IF;
    FOREACH obj IN ARRAY ARRAY['league','team','season','stage','participation','fixture','player',
        'import_run','import_page','publication','table_snapshot','table_row','player_season_team',
        'sync_cursor','match_event','match_stats'] LOOP
        EXECUTE format('GRANT SELECT ON %I.%I TO %I',ns,obj,app);
        EXECUTE format('REVOKE INSERT,UPDATE,DELETE ON %I.%I FROM %I',ns,obj,app);
        EXECUTE format('GRANT SELECT,INSERT,UPDATE ON %I.%I TO %I',ns,obj,importer);
    END LOOP;
    IF ns='public' THEN
        -- Active-source publication only. The importer cannot change batch status.
        EXECUTE format('GRANT SELECT,UPDATE(activated_at) ON provider_batch TO %I',importer);
        EXECUTE format('GRANT SELECT,INSERT ON league_source,team_source,player_source,fixture_source,roster_evidence TO %I',importer);
        EXECUTE format('GRANT SELECT,INSERT,UPDATE ON season_evidence,sync_due TO %I',importer);
        EXECUTE format('GRANT SELECT,INSERT,UPDATE(used,remaining,retry_after,request_times,observed_at)
            ON request_budget TO %I',importer);
        EXECUTE format('GRANT SELECT,INSERT,UPDATE,DELETE ON roster_work,roster_checkpoint TO %I',importer);
        EXECUTE format('GRANT DELETE ON player_season_team TO %I',importer);
        EXECUTE format('GRANT SELECT ON club_alias TO %I',importer);
    END IF;
    -- Keep push secrets out of the publication connection.
    EXECUTE format('GRANT DELETE ON import_page,match_event,match_stats,publication TO %I',importer);
    EXECUTE format('GRANT SELECT,INSERT ON fixture_kickoff_history,football_event,inbox_item,delivery TO %I',importer);
    EXECUTE format('GRANT SELECT,INSERT,UPDATE ON fixture_baseline,reminder,account_inbox TO %I',importer);
    EXECUTE format('GRANT SELECT ON favorite_team,favorite_fixture,favorite_league,event_preference TO %I',importer);
    EXECUTE format('GRANT SELECT (sid,account_id,expires_at,revoked_at) ON login_session TO %I,%I',importer,sender);
    EXECUTE format('GRANT SELECT (id,sid,generation,enabled) ON push_device TO %I',importer);

    EXECUTE format('GRANT INSERT ON delivery TO %I',app);
    EXECUTE format('GRANT SELECT,UPDATE(challenge_hash,dispatched),DELETE ON push_challenge TO %I',sender);
    EXECUTE format('GRANT SELECT ON football_event TO %I',app);
    EXECUTE format('GRANT SELECT,INSERT,DELETE ON favorite_league TO %I',app);
    EXECUTE format('GRANT SELECT,INSERT,UPDATE ON event_preference,account_inbox TO %I',app);
    EXECUTE format('GRANT SELECT,INSERT,UPDATE,DELETE ON push_challenge,push_device TO %I',app);
    EXECUTE format('GRANT SELECT,INSERT ON read_operation TO %I',app);
    EXECUTE format('GRANT SELECT,DELETE,UPDATE(read_at) ON inbox_item TO %I',app);
    EXECUTE format('GRANT SELECT,DELETE,UPDATE(status) ON delivery TO %I',app);

    EXECUTE format('GRANT SELECT ON football_event,inbox_item,fixture,league,team,season,event_preference TO %I',sender);
    EXECUTE format('GRANT SELECT(id,sid,generation,enabled,endpoint,p256dh,auth,guest_time,last_cutoff),
        UPDATE(enabled,last_cutoff,generation) ON push_device TO %I',sender);
    EXECUTE format('GRANT SELECT,INSERT,UPDATE(status,attempt,lease_until) ON delivery TO %I',sender);
END
$grants$;
