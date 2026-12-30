package vn.football.catalog;

import java.util.*;
import java.sql.Timestamp;
import vn.football.ingestion.FootballSource;
import vn.football.ingestion.ProviderIdentity;
import static vn.football.ingestion.ProviderIdentity.Kind.*;
import static vn.football.ingestion.FootballSource.HIGHLIGHTLY;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.football.ingestion.FootballClient;
import vn.football.ingestion.ImportPublisher;

@Service
@org.springframework.context.annotation.Profile("free & !real & !demo & !probe")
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

    public record Scope(long season, Map<Long,Long> teams, Map<String,Long> stages) {}

    // Called inside the publication transaction after validating the complete schedule.
    public static Scope saveHighlightly(JdbcTemplate db, ProviderIdentity ids, long run,
            Competition.Verified verified, List<FootballSource.Fixture> fixtures) {
        var league = verified.league();
        var season = verified.season();
        Long leagueId = ids.internal(LEAGUE,HIGHLIGHTLY,league.id());
        if (leagueId==null) {
            leagueId = db.queryForObject("""
                insert into league(provider,external_id,name,country) values(?,?,?,?) returning id
                """,Long.class,HIGHLIGHTLY,league.id(),league.name(),league.country());
            ids.bind(LEAGUE,HIGHLIGHTLY,league.id(),leagueId,"/leagues country and seasons");
        } else {
            db.update("update league set name=?,country=? where id=?",league.name(),league.country(),leagueId);
        }
        if (season.current()) db.update("update season set is_current=false where league_id=? and is_current",leagueId);
        long seasonId = db.queryForObject("""
            insert into season(league_id,start_year,starts_on,ends_on,label,is_current,coverage,schedule_import)
            values(?,?,?,?,?,?,?::jsonb,?)
            on conflict(league_id,start_year) do update set starts_on=excluded.starts_on,ends_on=excluded.ends_on,
                label=excluded.label,is_current=excluded.is_current,coverage=excluded.coverage,
                schedule_import=excluded.schedule_import returning id
            """,Long.class,leagueId,season.year(),season.start(),season.end(),season.label(),
            season.current(),season.coverage().toString(),run);
        db.update("""
            insert into season_evidence(league_id,start_year,starts_on,ends_on,zone,source_url,verified_at,confirmed_ranges)
            values(?,?,?,?,?,?,?,?::tstzmultirange)
            on conflict(league_id,start_year) do update set starts_on=excluded.starts_on,ends_on=excluded.ends_on,
                zone=excluded.zone,source_url=excluded.source_url,verified_at=excluded.verified_at,
                confirmed_ranges=excluded.confirmed_ranges
            """,leagueId,season.year(),season.start(),season.end(),verified.zone().getId(),
            verified.url(),Timestamp.from(verified.verifiedAt()),verified.ranges());

        var teams = new LinkedHashMap<Long,String>();
        var stages = new HashMap<String,Long>();
        for (var match : fixtures) {
            stages.computeIfAbsent(match.stage(),name -> db.queryForObject("""
                insert into stage(season_id,name,has_table) values(?,?,?)
                on conflict(season_id,name,group_code) do update set has_table=excluded.has_table returning id
                """,Long.class,seasonId,name,"Regular Season".equals(name)));
            for (var team : List.of(match.home(),match.away())) {
                var old = teams.putIfAbsent(team.id(),team.name());
                if (old!=null && !old.equals(team.name())) throw new IllegalStateException("TEAM_CONFLICT");
            }
        }
        if (!stages.containsKey("Regular Season")) throw new IllegalStateException("MISSING_MAIN_STAGE");
        db.update("update participation set active=false where season_id=?",seasonId);
        var internal = new HashMap<Long,Long>();
        teams.forEach((external,name) -> {
            Long id = ids.internal(TEAM,HIGHLIGHTLY,external);
            if (id==null) {
                id = db.queryForObject("insert into team(provider,external_id,name) values(?,?,?) returning id",
                    Long.class,HIGHLIGHTLY,external,name);
                ids.bind(TEAM,HIGHLIGHTLY,external,id,"/matches team");
            } else db.update("update team set name=? where id=?",name,id);
            db.update("""
                insert into participation(season_id,team_id,active) values(?,?,true)
                on conflict(season_id,team_id) do update set active=true
                """,seasonId,id);
            internal.put(external,id);
        });
        return new Scope(seasonId,internal,stages);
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
            """, Long.class, vn.football.ingestion.FootballSource.ARCHIVE, league.id(), league.name(), league.country());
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
                """, Long.class, vn.football.ingestion.FootballSource.ARCHIVE, team.get("id").asInt(), team.get("name").asString());
            db.update("insert into participation(season_id,team_id) values(?,?) on conflict(season_id,team_id) do update set active=true", seasonId, id);
        }
    }
}
