CREATE TABLE player_season_team (
    player_id bigint REFERENCES player,
    season_id bigint,
    team_id bigint,
    position text,
    appearances integer CHECK (appearances >= 0),
    goals integer CHECK (goals >= 0),
    assists integer CHECK (assists >= 0),
    PRIMARY KEY (player_id, season_id, team_id),
    FOREIGN KEY (season_id, team_id) REFERENCES participation
);
CREATE INDEX squad_members ON player_season_team(season_id,team_id);
