package vn.football.catalog;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.football.ingestion.FootballClient;
import vn.football.ingestion.ImportPublisher;

@Service
public class CatalogImporter {
    private final JdbcTemplate db;
    private final FootballClient client;
    private final ImportPublisher publisher;
    private final JsonMapper json;

    public CatalogImporter(JdbcTemplate db, FootballClient client, ImportPublisher publisher, JsonMapper json) {
        this.db = db;
        this.client = client;
        this.publisher = publisher;
        this.json = json;
    }

    record Entry(Competition league, Competition.Season season, List<JsonNode> teams) {}

    public void refresh() {
        long run = publisher.begin("catalog");
        try {
            List<Entry> entries = new ArrayList<>();
            for (var league : Competition.SUPPORTED) {
                for (var season : league.seasons(client)) {
                    var response=client.get("teams", Map.of("league",league.id(),"season",season.year()));
                    var rows=response.path("response");
                    if (!rows.isArray() || response.at("/paging/current").asInt(1)!=1
                            || response.at("/paging/total").asInt(1)!=1
                            || (response.has("results") && (!response.get("results").isIntegralNumber()
                            || response.get("results").asLong()!=rows.size())))
                        throw new IllegalStateException("INCOMPLETE_TEAMS");
                    var teams=rows.valueStream().map(node->node.path("team")).toList();
                    if (teams.stream().map(team->team.path("id").asLong()).distinct().count()!=teams.size())
                        throw new IllegalStateException("DUPLICATE_TEAM");
                    if (teams.isEmpty()) throw new IllegalStateException("EMPTY_TEAMS");
                    var entry = new Entry(league, season, teams);
                    entries.add(entry);
                    publisher.stage(run, entries.size(), Competition.SUPPORTED.size()*2, json.writeValueAsString(entry));
                }
            }
            publisher.publish(run, null, pages -> entries.forEach(this::save));
        } catch (RuntimeException e) {
            publisher.fail(run);
            throw e;
        }
    }

    private void save(Entry entry) {
        var league = entry.league();
        var season = entry.season();
        Long leagueId = db.queryForObject("""
            insert into league(provider,external_id,name,country) values(?,?,?,?)
            on conflict(provider,external_id) do update set name=excluded.name,country=excluded.country
            returning id
            """, Long.class, ImportPublisher.PROVIDER, league.id(), league.name(), league.country());
        if (season.current()) {
            db.update("update season set is_current=false where league_id=? and is_current", leagueId);
        }
        Long seasonId = db.queryForObject("""
            insert into season(league_id,start_year,starts_on,ends_on,label,is_current,coverage)
            values(?,?,?,?,?,?,?::jsonb)
            on conflict(league_id,start_year) do update set starts_on=excluded.starts_on,ends_on=excluded.ends_on,
                label=excluded.label,is_current=excluded.is_current,coverage=excluded.coverage returning id
            """, Long.class, leagueId, season.year(), season.start(), season.end(), season.label(),
            season.current(), season.coverage().toString());
        db.update("""
            insert into stage(season_id,name,has_table) values(?,'Regular Season',true)
            on conflict (season_id,name,group_code) do update set has_table=excluded.has_table
            """, seasonId); // Coverage describes source access, not the competition format.
        db.update("update participation set active=false where season_id=?",seasonId);
        for (var team : entry.teams()) {
            if (team.path("id").asInt() <= 0 || !team.path("name").isString()) {
                throw new IllegalStateException("INVALID_TEAM");
            }
            Long id = db.queryForObject("""
                insert into team(provider,external_id,name) values(?,?,?)
                on conflict(provider,external_id) do update set name=excluded.name returning id
                """, Long.class, ImportPublisher.PROVIDER, team.get("id").asInt(), team.get("name").asString());
            db.update("insert into participation(season_id,team_id) values(?,?) on conflict(season_id,team_id) do update set active=true", seasonId, id);
        }
    }
}
