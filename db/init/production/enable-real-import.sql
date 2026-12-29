-- Optional only when the Real web process also runs the scheduled importer.
BEGIN;
GRANT INSERT, UPDATE ON public.league, public.team, public.season, public.stage,
    public.participation, public.fixture, public.player, public.player_season_team,
    public.import_run, public.import_page, public.publication, public.table_snapshot,
    public.table_row, public.sync_cursor, public.match_event, public.match_stats
    TO football_public_web;
GRANT DELETE ON public.import_page, public.player_season_team, public.match_event,
    public.match_stats TO football_public_web;
COMMIT;
