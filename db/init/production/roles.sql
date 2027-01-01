-- Apply explicitly as database administrator on a dedicated production database.
-- Set search_path to the single target schema first. Logins start without passwords.
DO $roles$
DECLARE
    ns text := current_schema();
    migrator text := 'football_' || ns || '_flyway';
    app text := 'football_' || ns || '_web';
    role_name text;
    obj text;
BEGIN
    IF ns IS NULL OR ns NOT IN ('public','free_archive') THEN
        RAISE EXCEPTION 'Select a production schema first';
    END IF;
    FOREACH role_name IN ARRAY ARRAY[migrator,app,'football_' || ns || '_import','football_' || ns || '_sender'] LOOP
        IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname=role_name) THEN
            EXECUTE format('CREATE ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION NOBYPASSRLS',role_name);
        ELSIF EXISTS (SELECT FROM pg_roles WHERE rolname=role_name AND
            (rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls OR
             EXISTS (SELECT FROM pg_auth_members WHERE member=pg_roles.oid))) THEN
            RAISE EXCEPTION 'Unexpected privileged role';
        END IF;
        EXECUTE format('ALTER ROLE %I IN DATABASE %I SET search_path=%I',role_name,current_database(),ns);
    END LOOP;
    EXECUTE format('REVOKE CREATE ON SCHEMA %I FROM PUBLIC',ns);
    EXECUTE format('GRANT USAGE, CREATE ON SCHEMA %I TO %I',ns,migrator);
    EXECUTE format('GRANT USAGE ON SCHEMA %I TO %I',ns,app);
    EXECUTE format('GRANT USAGE ON SCHEMA %I TO %I,%I',ns,
                   'football_' || ns || '_import','football_' || ns || '_sender');
    -- Transfer only known objects. Identity sequences follow their owning tables.
    FOR obj IN SELECT tablename FROM pg_tables WHERE schemaname=ns AND tablename IN
        ('flyway_schema_history','league','team','season','stage','participation','fixture','player',
         'import_run','import_page','publication','table_snapshot','table_row','player_season_team',
         'sync_cursor','match_event','match_stats','user_account','login_session','mail_job',
         'mail_challenge','auth_limit','favorite_team','favorite_fixture',
         'league_source','team_source','fixture_source','player_source','club_alias','season_evidence',
         'request_budget','provider_batch','fixture_kickoff_history','roster_work','roster_checkpoint',
         'roster_evidence','coverage_generation','coverage_run','highlightly_progress','sync_due',
         'favorite_league','fixture_baseline','football_event','reminder','event_preference',
         'account_inbox','read_operation','inbox_item','push_device','push_challenge','delivery')
    LOOP
        EXECUTE format('ALTER TABLE %I.%I OWNER TO %I',ns,obj,migrator);
        EXECUTE format('REVOKE ALL ON TABLE %I.%I FROM %I',ns,obj,app);
    END LOOP;
    FOR obj IN SELECT routine_name FROM information_schema.routines WHERE routine_schema=ns
        AND routine_name IN ('check_match_team','check_table_participant','invalidate_fixture_details','advance_fixture_revision','remember_kickoff')
    LOOP
        EXECUTE format('ALTER FUNCTION %I.%I() OWNER TO %I',ns,obj,migrator);
    END LOOP;
END
$roles$;
