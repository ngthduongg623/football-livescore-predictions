package vn.football.matches;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import vn.football.ingestion.FootballClient;
import vn.football.ingestion.ImportPublisher;

@Service
public class MatchDetailImporter {
    private final JdbcTemplate db;
    private final FootballClient source;
    private final ImportPublisher publisher;

    public MatchDetailImporter(JdbcTemplate db, FootballClient source, ImportPublisher publisher) {
        this.db = db;
        this.source = source;
        this.publisher = publisher;
    }

    private record Fixture(long id, long external, long home, long away, long homeExternal, long awayExternal,
                           long season, long stage, long revision) {
        long team(JsonNode item) {
            long team = item.at("/team/id").asLong();
            if (team == homeExternal) return home;
            if (team == awayExternal) return away;
            throw new IllegalStateException("WRONG_TEAM");
        }
    }

    // Due dates are per fixture, independent of scheduler restarts.
    public void refresh() {
        var due = db.query("""
            select f.id,f.external_id,h.id,a.id,h.external_id,a.external_id,f.season_id,f.stage_id,f.detail_revision
            from fixture f join team h on h.id=f.home_id join team a on a.id=f.away_id
            join season s on s.id=f.season_id
            join season c on c.league_id=s.league_id and c.is_current
            left join publication p on p.provider=f.provider and p.scope='details:'||f.id
            where f.provider=? and f.status='FINISHED' and s.start_year in (c.start_year,c.start_year-1)
              and (p.import_id is null or p.confirmed_at<=now()-interval '1 day'
                or (p.confirmed_at<=now()-interval '6 hours' and (
                  not exists(select from match_event e where e.fixture_id=f.id)
                  or (select count(*) from match_stats m where m.fixture_id=f.id
                    and num_nulls(m.possession_pct,m.shots,m.shots_on_target,m.corners,m.yellow_cards,m.red_cards)=0)<2)))
            order by (p.import_id is null and f.detail_revision>0) desc,
                     p.confirmed_at nulls first,f.kickoff_at desc nulls last,f.id
            """, (rs,n)->new Fixture(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getLong(4),
                rs.getLong(5),rs.getLong(6),rs.getLong(7),rs.getLong(8),rs.getLong(9)),ImportPublisher.PROVIDER);
        FootballClient.syncIndependent(source,due,fixture -> {
            if (source.remaining()>=2 && (!source.archive() || source.hasDetails(fixture.external()))) refresh(fixture);
        });
    }

    private void refresh(Fixture fixture) {
        long run = publisher.begin("details:"+fixture.id());
        try {
            var events = read("events",fixture.external());
            publisher.stage(run,1,2,events.toString());
            var statistics = read("statistics",fixture.external());
            publisher.stage(run,2,2,statistics.toString());
            publisher.publishChecked(run,null,()->{
                if (db.queryForList("""
                    select id from fixture where id=? and status='FINISHED' and home_id=? and away_id=?
                    and season_id=? and stage_id=? and detail_revision=? for update
                    """,Long.class,fixture.id(),fixture.home(),fixture.away(),fixture.season(),fixture.stage(),fixture.revision()).isEmpty()) {
                    throw new IllegalStateException("FIXTURE_CHANGED");
                }
            },(pages,duplicate)->{
                if (duplicate) return;
                db.update("delete from match_event where fixture_id=?",fixture.id());
                db.update("delete from match_stats where fixture_id=?",fixture.id());
                int ordinal = 0;
                for (var event : events) saveEvent(fixture,event,ordinal++);
                for (var side : statistics) saveStats(fixture,side);
            });
        } catch (RuntimeException failure) {
            publisher.fail(run);
            throw failure;
        }
    }

    private JsonNode read(String resource, long external) {
        var body = source.get("fixtures/"+resource,Map.of("fixture",external));
        var data = body.path("response");
        if (!data.isArray() || body.path("results").asInt(data.size())!=data.size()
                || body.at("/paging/total").asInt(1)>1 || body.at("/paging/current").asInt(1)!=1) {
            throw new IllegalStateException("INCOMPLETE_DETAILS");
        }
        return data;
    }

    private Long player(JsonNode player) {
        long external = player.path("id").asLong();
        String name = player.path("name").asString("");
        if (external<=0 || name.isBlank()) return null;
        return db.queryForObject("""
            insert into player(provider,external_id,name) values (?,?,?)
            on conflict(provider,external_id) do update set name=excluded.name returning id
            """,Long.class,ImportPublisher.PROVIDER,external,name);
    }

    private void saveEvent(Fixture fixture, JsonNode event, int ordinal) {
        int minute = event.at("/time/elapsed").asInt(-1);
        int added = event.at("/time/extra").asInt(0);
        String period = minute<=45 ? "FIRST_HALF" : minute<=90 ? "SECOND_HALF" : "EXTRA_TIME";
        String detail = event.path("detail").asString("").toLowerCase(Locale.ROOT);
        boolean revoked = detail.contains("goal cancelled") || detail.contains("goal disallowed");
        String kind = switch(event.path("type").asString("").toLowerCase(Locale.ROOT)) {
            case "goal" -> detail.contains("missed penalty") ? "MISSED_PENALTY" : "GOAL";
            case "card" -> detail.contains("red") ? "RED_CARD" : "YELLOW_CARD";
            case "subst" -> "SUBSTITUTION";
            case "var" -> revoked ? "GOAL" : "VAR";
            default -> throw new IllegalStateException("UNKNOWN_EVENT");
        };
        String key = event.hasNonNull("id") ? "id:"+event.get("id").asString() : "index:"+ordinal;
        db.update("""
            insert into match_event(fixture_id,event_key,period,minute,added_minute,ordinal,kind,
                team_id,player_id,related_player_id,revoked) values(?,?,?,?,?,?,?,?,?,?,?)
            """,fixture.id(),key,period,minute,added,ordinal,kind,fixture.team(event),
            player(event.path("player")),player(event.path("assist")),revoked);
    }

    private void saveStats(Fixture fixture, JsonNode side) {
        var values = new HashMap<String,Integer>();
        if (!side.path("statistics").isArray()) throw new IllegalStateException("INVALID_STATS");
        for (var stat : side.path("statistics")) {
            String type = stat.path("type").asString("");
            if (!Set.of("Ball Possession","Total Shots","Shots on Goal","Corner Kicks","Yellow Cards","Red Cards")
                    .contains(type) || !stat.hasNonNull("value")) continue;
            String value = stat.get("value").asString();
            if (type.equals("Ball Possession")) value = value.replaceFirst("%$","");
            values.put(type,Integer.valueOf(value));
        }
        db.update("""
            insert into match_stats(fixture_id,team_id,possession_pct,shots,shots_on_target,corners,yellow_cards,red_cards)
            values (?,?,?,?,?,?,?,?)
            """,fixture.id(),fixture.team(side),values.get("Ball Possession"),values.get("Total Shots"),
            values.get("Shots on Goal"),values.get("Corner Kicks"),values.get("Yellow Cards"),values.get("Red Cards"));
    }
}
