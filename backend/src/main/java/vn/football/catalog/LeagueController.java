package vn.football.catalog;

import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.football.api.ApiExceptionHandler.Failure;
import vn.football.api.ApiResponse;
import vn.football.ingestion.ScheduleSource;

@RestController
public class LeagueController {
    private final JdbcTemplate db;
    private final Environment environment;
    private final boolean demo;
    private final boolean free;

    public LeagueController(JdbcTemplate db, Environment environment) {
        this.db = db;
        this.environment = environment;
        this.free=environment.matchesProfiles("free");
        this.demo = environment.matchesProfiles("demo");
    }

    record Stage(String id, String name, String groupCode, boolean hasTable) {}
    record Season(String id, String label, boolean current, List<Stage> stages) {}
    record League(String id, String name, String country, List<Season> seasons) {}

    @GetMapping("/api/v1/health")
    public Map<String,String> health() {
        db.queryForObject("select 1",Integer.class);
        return Map.of("status","UP","mode",demo?"DEMO":free?"FREE":"REAL");
    }

    @GetMapping("/api/v1/leagues")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ApiResponse<List<League>> leagues() {
        var source = ScheduleSource.resolve(db,environment);
        var meta = db.query("""
            select p.confirmed_at, exists (
                select from import_run r where r.provider=p.provider and r.scope=p.scope
                and r.id>p.import_id and r.status='FAILED'
            ) as stale from publication p where provider=? and scope='catalog' and %s
            """.formatted(source.published()), (rs, i) -> new ApiResponse.Meta(demo ? "DEMO" : free ? "FREE" : "REAL",
                rs.getTimestamp(1).toInstant(), rs.getBoolean(2)), source.provider());
        if (meta.isEmpty()) throw new Failure(503);
        Map<String, League> leagues = new LinkedHashMap<>();
        Map<String, Season> seasons = new HashMap<>();
        db.query("""
            select l.id,l.name,l.country,s.id,s.label,s.is_current,g.id,g.name,g.group_code,g.has_table
            from league l join season c on c.league_id=l.id and c.is_current
            join lateral (select * from season where league_id=l.id and start_year<=c.start_year
                          order by start_year desc limit 2) s on true
            left join stage g on g.season_id=s.id
            where %s order by l.name,l.id,s.start_year desc,g.name,g.group_code
            """.formatted(source.league()), rs -> {
                String leagueId = rs.getString(1);
                if (!leagues.containsKey(leagueId)) {
                    leagues.put(leagueId, new League(leagueId, rs.getString(2), rs.getString(3), new ArrayList<>()));
                }
                String seasonId = rs.getString(4);
                if (!seasons.containsKey(seasonId)) {
                    var season = new Season(seasonId, rs.getString(5), rs.getBoolean(6), new ArrayList<>());
                    seasons.put(seasonId, season);
                    leagues.get(leagueId).seasons().add(season);
                }
                if (rs.getString(7) != null) {
                    seasons.get(seasonId).stages().add(new Stage(rs.getString(7), rs.getString(8),
                        rs.getString(9), rs.getBoolean(10)));
                }
            }, source.provider());
        return new ApiResponse<>(List.copyOf(leagues.values()), meta.getFirst());
    }
}
