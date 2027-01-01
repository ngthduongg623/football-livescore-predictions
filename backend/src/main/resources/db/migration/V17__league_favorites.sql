CREATE TABLE favorite_league (
    account_id uuid REFERENCES user_account ON DELETE CASCADE,
    league_id bigint REFERENCES league,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (account_id, league_id)
);
CREATE INDEX favorite_league_members ON favorite_league(league_id, account_id);
CREATE INDEX favorite_team_members ON favorite_team(team_id, account_id);
CREATE INDEX favorite_fixture_members ON favorite_fixture(fixture_id, account_id);
