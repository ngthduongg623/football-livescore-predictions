package vn.football.matches;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;
import vn.football.api.ApiExceptionHandler.Failure;
import vn.football.api.ApiResponse;
import vn.football.ingestion.ScheduleSource;
import vn.football.matches.ScheduleRepository.Match;
import vn.football.matches.ScheduleRepository.Ref;

@Repository
public class MatchDetailRepository {
    record Event(String id, String period, int minute, int addedMinute, String kind, String teamId,
                 Ref player, Ref relatedPlayer, boolean revoked) {}
    record Stats(Integer possessionPct, Integer shots, Integer shotsOnTarget, Integer corners,
                 Integer yellowCards, Integer redCards) {}
    record Comparison(Stats home, Stats away) {}
    record Detail(@JsonUnwrapped Match match, List<Event> events, Comparison stats) {}
    private static final Stats EMPTY = new Stats(null,null,null,null,null,null);
    private final JdbcTemplate db;
    private final Environment env;
    private final boolean demo;
    private final boolean archive;

    public MatchDetailRepository(JdbcTemplate db, Environment environment) {
        this.db = db;
        env=environment;
        archive=environment.matchesProfiles("free");
        demo = environment.matchesProfiles("demo");
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public ApiResponse<Detail> read(long id) {
        var source=ScheduleSource.resolve(db,env);
        var matches = db.query("""
            select f.*,l.id league_id,l.name league_name,h.name home_name,a.name away_name
            from fixture f join season s on s.id=f.season_id join league l on l.id=s.league_id
            join season c on c.league_id=l.id and c.is_current
            join team h on h.id=f.home_id join team a on a.id=f.away_id
            where f.id=? and %s and s.start_year in (c.start_year,c.start_year-1)
            """.formatted(source.highlightly()?source.fixture():"f.provider=?"),(rs,n)->ScheduleRepository.match(rs),id,source.provider());
        if (matches.isEmpty()) throw new Failure(404);
        var match = matches.getFirst();
        var meta = metadata(source,match);
        if (source.highlightly() && !"FINISHED".equals(match.status()) && !db.queryForObject("""
            select exists(select from publication p join import_run r on r.id=p.import_id
              join provider_batch b using(batch_id) where b.status='ACTIVE' and p.provider='highlightly'
              and p.scope=?)
            """,Boolean.class,"details:"+id))
            return new ApiResponse<>(new Detail(match,List.of(),new Comparison(EMPTY,EMPTY)),meta);
        var events = db.query("""
            select e.*,p.name player_name,r.name related_player_name from match_event e
            left join player p on p.id=e.player_id left join player r on r.id=e.related_player_id
            where e.fixture_id=?
            order by case e.period when 'FIRST_HALF' then 1 when 'SECOND_HALF' then 2
                when 'EXTRA_TIME' then 3 else 4 end, e.minute,e.added_minute,e.ordinal
            """,(rs,n)->new Event(rs.getString("event_key"),rs.getString("period"),rs.getInt("minute"),
                rs.getInt("added_minute"),rs.getString("kind"),rs.getString("team_id"),
                player(rs,"player"),player(rs,"related_player"),rs.getBoolean("revoked")),id);
        Map<String,Stats> sides = new HashMap<>();
        db.query("select * from match_stats where fixture_id=?",rs->{
            sides.put(rs.getString("team_id"),new Stats(rs.getObject("possession_pct",Integer.class),
                rs.getObject("shots",Integer.class),rs.getObject("shots_on_target",Integer.class),
                rs.getObject("corners",Integer.class),rs.getObject("yellow_cards",Integer.class),
                rs.getObject("red_cards",Integer.class)));
        },id);
        var comparison = new Comparison(sides.getOrDefault(match.home().id(),EMPTY),
            sides.getOrDefault(match.away().id(),EMPTY));
        return new ApiResponse<>(new Detail(match,events,comparison),meta);
    }

    private Ref player(ResultSet rs, String key) throws SQLException {
        String id = rs.getString(key+"_id");
        return id == null ? null : new Ref(id,rs.getString(key+"_name"));
    }

    private ApiResponse.Meta metadata(ScheduleSource source, Match match) {
        String schedule = demo ? "fixtures" : "fixtures:"+match.seasonId();
        String details = "details:"+match.id();
        return db.queryForObject("""
            select min(p.confirmed_at) confirmed, count(*) filter(where p.scope in ('catalog',?)) required,
                bool_or(exists(select from import_run r where r.provider=p.provider and r.scope=p.scope
                    and r.id>p.import_id and r.status='FAILED')) stale,
                bool_or(p.scope=?) has_details
            from publication p where p.provider=? and p.scope in ('catalog',?,?) and %s
            """.formatted(source.published()),(rs,n)->{
                if (rs.getInt("required")!=2) throw new Failure(503);
                // A corrected result invalidates the previous publication until reconciliation.
                if ("FINISHED".equals(match.status()) && !rs.getBoolean("has_details")) {
                    if (archive) return new ApiResponse.Meta("FREE",rs.getTimestamp("confirmed").toInstant(),true);
                    throw new Failure(503);
                }
                return new ApiResponse.Meta(demo?"DEMO":archive?"FREE":"REAL",rs.getTimestamp("confirmed").toInstant(),
                    rs.getBoolean("stale"));
            },schedule,details,source.provider(),schedule,details);
    }
}
