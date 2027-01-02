package vn.football.matches;

import vn.football.ingestion.HighlightlyImport;
import vn.football.ingestion.FootballSource;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import vn.football.ingestion.FootballClient;
import vn.football.ingestion.ImportPublisher;

@Service
@org.springframework.context.annotation.Profile("free & !real & !demo & !probe")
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
                rs.getLong(5),rs.getLong(6),rs.getLong(7),rs.getLong(8),rs.getLong(9)),vn.football.ingestion.FootballSource.ARCHIVE);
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
            """,Long.class,vn.football.ingestion.FootballSource.ARCHIVE,external,name);
    }

    private void saveEvent(Fixture fixture, JsonNode event, int ordinal) {
        int minute = event.at("/time/elapsed").asInt(-1);
        int added = event.at("/time/extra").asInt(0);
        String period = minute<=45 ? "FIRST_HALF" : minute<=90 ? "SECOND_HALF" : "EXTRA_TIME";
        String detail = event.path("detail").asString("").toLowerCase(Locale.ROOT);
        boolean revoked = detail.equals("penalty cancelled") || detail.contains("goal cancelled") || detail.contains("goal disallowed");
        String kind = switch(event.path("type").asString("").toLowerCase(Locale.ROOT)) {
            case "goal" -> detail.contains("missed penalty") ? "MISSED_PENALTY" : "GOAL";
            case "card" -> detail.contains("red") ? "RED_CARD" : "YELLOW_CARD";
            case "subst" -> "SUBSTITUTION";
            case "var" -> Set.of("penalty confirmed","penalty cancelled").contains(detail) ? "PENALTY_AWARDED" : revoked ? "GOAL" : "VAR";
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

    @Service("highlightlyDetails")
    @org.springframework.context.annotation.Profile("real & !demo & !free & !probe & !coverage")
    public record Highlightly(HighlightlyImport input) {
        private record Context(Fixture fixture,int home,int away,Integer homePen,Integer awayPen,String status) {}
        private Context context(long id,boolean lock) {
            return input.db().query("""
                select f.*,x.external_id match_ext,h.external_id home_ext,a.external_id away_ext
                from fixture f join fixture_source x on x.internal_id=f.id and x.provider='highlightly'
                join team_source h on h.internal_id=f.home_id and h.provider=x.provider
                join team_source a on a.internal_id=f.away_id and a.provider=x.provider
                join publication p on p.import_id=f.schedule_import and p.scope='fixtures:'||f.season_id
                join import_run r on r.id=p.import_id join provider_batch b on b.batch_id=r.batch_id
                where f.id=? and f.status in ('FINISHED','FIRST_HALF','SECOND_HALF','HALF_TIME','EXTRA_TIME','PENALTIES') and p.provider=x.provider
                and (b.status='ACTIVE' or (b.status='PREPARING' and starts_with(current_schema(),'hly_stage_')))
                """+(lock?" for update of f":""),(rs,n)->new Context(new Fixture(id,rs.getLong("match_ext"),
                rs.getLong("home_id"),rs.getLong("away_id"),rs.getLong("home_ext"),rs.getLong("away_ext"),
                rs.getLong("season_id"),rs.getLong("stage_id"),rs.getLong("detail_revision")),
                rs.getInt("home_goals"),rs.getInt("away_goals"),rs.getObject("home_pen",Integer.class),
                rs.getObject("away_pen",Integer.class),rs.getString("status")),id).stream().findFirst()
                .orElseThrow(()->new IllegalStateException("FIXTURE_CHANGED"));
        }

        /** True only for a complete SC-004 sample. Partial measurements remain readable. */
        public boolean refresh(long id,java.time.Instant updated) {
            var before=context(id,false);
            var f=before.fixture();
            var season=input.season(f.season(),false);
            var publisher=input.publisher();
            long run=input.begin("details:"+id,season);
            try {
                var row=input.one("matches/"+f.external(),f.external());
                var events=row.path("events");
                var score=row.at("/state/score");
                if (!events.isArray() || HighlightlyImport.id(row.at("/league/id"))!=season.league()
                        || HighlightlyImport.id(row.at("/league/season"))!=season.year()
                        || HighlightlyImport.id(row.at("/homeTeam/id"))!=f.homeExternal()
                        || HighlightlyImport.id(row.at("/awayTeam/id"))!=f.awayExternal()
                        || !FixtureImporter.highlightlyStatus(row.at("/state/description").asString("")).name().equals(before.status())
                        || !Objects.equals(FixtureImporter.pair(score.path("current")),
                            new FootballSource.Score(before.home(),before.away()))
                        || !Objects.equals(FixtureImporter.pair(score.path("penalties")),before.homePen()==null ? null :
                            new FootballSource.Score(before.homePen(),before.awayPen())))
                    throw new IllegalStateException("WRONG_DETAIL");
                var stats=new TreeMap<Long,Map<String,Integer>>();
                readStats(f,row.path("statistics"),stats);
                if (stats.size()!=2 || stats.values().stream().anyMatch(v->!v.containsKey("shots") || !v.containsKey("target"))) {
                    if(before.status().equals("FINISHED") && input.api().optionalAvailable())
                        readStats(f,input.get("statistics/"+f.external()),stats);
                }
                publisher.stage(run,1,1,input.json().writeValueAsString(Map.of("events",events,"stats",stats)));
                publisher.publishChecked(run,updated,()->{
                    input.check(season);
                    if (!context(id,true).equals(before)) throw new IllegalStateException("FIXTURE_CHANGED");
                },(pages,same)->{
                    var db=input.db();
                    db.update("delete from match_event where fixture_id=?",id);
                    db.update("delete from match_stats where fixture_id=?",id);
                    int index=0;
                    for (var event:events) save(f,event,index++);
                    stats.forEach((team,v)->db.update("""
                        insert into match_stats(fixture_id,team_id,possession_pct,shots,shots_on_target,corners,yellow_cards,red_cards)
                        values(?,?,?,?,?,?,?,?)
                        """,id,team,v.get("possession"),v.get("shots"),v.get("target"),v.get("corners"),
                        v.get("yellow"),v.get("red")));
                });
                return !events.isEmpty() && stats.size()==2 &&
                    stats.values().stream().allMatch(v->v.containsKey("target"));
            } catch (RuntimeException e) {
                publisher.fail(run,e);
                throw e;
            }
        }

        private void readStats(Fixture f,JsonNode sides,Map<Long,Map<String,Integer>> stats) {
            if (sides.isMissingNode() || sides.isNull()) return;
            if (!sides.isArray()) throw new IllegalStateException("INVALID_STATS");
            var seen=new HashSet<Long>();
            for (var side:sides) {
                HighlightlyImport.id(side.at("/team/id"));
                long team=f.team(side);
                if (!seen.add(team) || !side.path("statistics").isArray()) throw new IllegalStateException("INVALID_STATS");
                var values=stats.computeIfAbsent(team,k->new TreeMap<>());
                for (var item:side.path("statistics")) {
                    var key=switch(item.path("displayName").asString("")) {
                        case "Possession" -> "possession";
                        case "Total shots","Total Shots" -> "shots";
                        case "Shots on target" -> "target";
                        case "Yellow cards" -> "yellow";
                        case "Red cards" -> "red";
                        case "Corners" -> "corners";
                        default -> null;
                    };
                    if (key==null || !item.hasNonNull("value")) continue;
                    var value=item.path("value");
                    int number;
                    if (key.equals("possession")) {
                        if (!value.isNumber() || value.asDouble()<0 || value.asDouble()>1)
                            throw new IllegalStateException("INVALID_POSSESSION");
                        number=(int)Math.round(value.asDouble()*100);
                    } else number=HighlightlyImport.count(value);
                    var old=values.putIfAbsent(key,number);
                    if (old!=null && old!=number) throw new IllegalStateException("CONFLICTING_STAT");
                }
            }
        }

        private Long person(JsonNode event,String id,String name) {
            if (!event.hasNonNull(id)) return null;
            return input.player(HighlightlyImport.id(event.path(id)),event.path(name).asString(""),"/matches event");
        }

        private void save(Fixture f,JsonNode e,int ordinal) {
            String time=e.path("time").asString("");
            if (!time.matches("[0-9]{1,3}([+][0-9]{1,2})?")) throw new IllegalStateException("INVALID_TIME");
            var parts=time.split("[+]");
            int minute=Integer.parseInt(parts[0]),added=parts.length==2?Integer.parseInt(parts[1]):0;
            String period=minute<=45?"FIRST_HALF":minute<=90?"SECOND_HALF":"EXTRA_TIME";
            var type=e.path("type").asString("").toLowerCase(Locale.ROOT);
            boolean goalRevoked=Set.of("goal cancelled","goal disallowed","cancelled goal","disallowed goal","var goal cancelled","var goal disallowed").contains(type);
            boolean revoked=goalRevoked || type.equals("var penalty cancelled");
            String kind=goalRevoked?"GOAL":switch(type) {
                case "var penalty","var penalty cancelled" -> "PENALTY_AWARDED";
                case "goal","own goal","penalty" -> "GOAL";
                case "missed penalty" -> "MISSED_PENALTY";
                case "yellow card" -> "YELLOW_CARD";
                case "red card","second yellow card" -> "RED_CARD";
                case "substitution" -> "SUBSTITUTION";
                case "var","var goal confirmed" -> "VAR";
                default -> throw new IllegalStateException("UNKNOWN_EVENT");
            };
            HighlightlyImport.id(e.at("/team/id"));
            String key=e.hasNonNull("id")?"id:"+e.path("id").asString():"index:"+ordinal;
            input.db().update("""
                insert into match_event(fixture_id,event_key,period,minute,added_minute,ordinal,kind,
                    team_id,player_id,related_player_id,revoked) values(?,?,?,?,?,?,?,?,?,?,?)
                """,f.id(),key,period,minute,added,ordinal,kind,f.team(e),person(e,"playerId","player"),
                person(e,"assistingPlayerId",kind.equals("SUBSTITUTION")?"substituted":"assist"),revoked);
        }
    }
}
