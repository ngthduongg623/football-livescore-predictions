package vn.football.matches;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;
import vn.football.api.ApiExceptionHandler.*;
import vn.football.api.ApiResponse;
import vn.football.ingestion.ScheduleSource;

@Repository
public class ScheduleRepository {
    public record Ref(String id, String name) {}
    public record Score(int home, int away) {}
    public record Match(String id, Ref league, String seasonId, String stageId, String round, Ref home, Ref away,
                 Instant kickoffAt, LocalDate scheduledDate, String status, Integer minute, Score score, Score penalties) {}
    private record Publication(Instant confirmed, boolean stale) {}
    private record Window(long league, long current, long previous, DateRange range,
                          LocalDate currentStart, LocalDate previousEnd) {}

    private final JdbcTemplate db;
    private final Environment environment;
    private final boolean demo;
    private final boolean archive;

    public ScheduleRepository(JdbcTemplate db, Environment environment) {
        this.db = db;
        this.environment = environment;
        this.archive=environment.matchesProfiles("free");
        this.demo = environment.matchesProfiles("demo");
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public ApiResponse<List<Match>> read(LocalDate date, ZoneId zone, Long leagueId) {
        return read(date,zone,leagueId,null);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public ApiResponse<List<Match>> read(LocalDate date, ZoneId zone, Long leagueId, UUID owner) {
        var selection = ScheduleSource.resolve(db,environment);
        String provider = selection.provider();
        Map<String,Publication> publications = new HashMap<>();
        db.query("""
            select p.scope,p.confirmed_at,exists(select from import_run r
              where r.provider=p.provider and r.scope=p.scope and r.id>p.import_id and r.status='FAILED')
            from publication p where provider=? and %s and (scope in ('catalog','fixtures') or starts_with(scope,'fixtures:'))
            """.formatted(selection.published()), rs -> {
                publications.put(rs.getString(1),new Publication(rs.getTimestamp(2).toInstant(),rs.getBoolean(3)));
            },provider);
        var catalog = publications.get("catalog");
        if (catalog == null) throw new Failure(503);
        List<Long> seasons = new ArrayList<>();
        var windows = db.query("""
            select l.id,c.id,p.id,p.starts_on,c.ends_on,min(f.kickoff_at),max(f.kickoff_at),
                   min(f.scheduled_date) filter(where f.kickoff_at is null),
                   max(f.scheduled_date) filter(where f.kickoff_at is null),
                   c.starts_on,p.ends_on
            from league l
            left join season c on c.league_id=l.id and c.is_current
            left join season p on p.league_id=l.id and p.start_year=c.start_year-1
            left join fixture f on f.season_id in (c.id,p.id) and %s
            where %s and (cast(? as bigint) is null or l.id=?)
            group by l.id,c.id,p.id
            """.formatted(selection.highlightly() ? selection.fixture() : """
                f.provider=? and exists(select from publication pub where pub.provider=l.provider
                    and pub.scope=case when l.provider='demo' then 'fixtures' else 'fixtures:'||f.season_id end)
                """,selection.league()), (rs,n) -> {
                if (rs.getObject(2)==null || rs.getObject(3)==null) throw new Failure(503);
                var from = rs.getObject(4,LocalDate.class);
                var to = rs.getObject(5,LocalDate.class);
                var previousEnd = rs.getObject(11,LocalDate.class);
                // In fallback mode only prior-season fixtures can join the range query.
                boolean fallback = !demo && !publications.containsKey("fixtures:"+rs.getLong(2));
                for (int col=6;col<=9;col++) {
                    if (rs.getObject(col)==null) continue;
                    LocalDate boundary = col<=7 ? rs.getTimestamp(col).toInstant().atZone(zone).toLocalDate()
                        : rs.getObject(col,LocalDate.class);
                    if (fallback && boundary.isAfter(previousEnd)) previousEnd = boundary;
                    if (boundary.isBefore(from)) from = boundary;
                    if (boundary.isAfter(to)) to = boundary;
                }
                return new Window(rs.getLong(1),rs.getLong(2),rs.getLong(3),new DateRange(from,to),
                    rs.getObject(10,LocalDate.class),previousEnd);
            },provider,provider,leagueId,leagueId);
        if (windows.isEmpty()) throw new Failure(leagueId==null ? 503 : 404);
        List<DateRange> ranges = new ArrayList<>();
        Instant confirmed = catalog.confirmed();
        boolean stale = catalog.stale();
        for (var window : windows) {
            ranges.add(window.range());
            seasons.add(window.previous());
            if (demo || publications.containsKey("fixtures:"+window.current())) {
                seasons.add(window.current());
                continue;
            }
            // CatalogImporter preserves the former current season's id on rollover.
            // Only its published dates are safe to serve until the new import succeeds.
            if (date.isBefore(window.range().from()) || date.isAfter(window.previousEnd())
                    || !date.isBefore(window.currentStart())) throw new Failure(503);
            stale = true;
        }
        for (long id : seasons) {
            var source = publications.get(demo ? "fixtures" : "fixtures:"+id);
            if (source == null) throw new Failure(503);
            if (source.confirmed().isBefore(confirmed)) confirmed = source.confirmed();
            stale |= source.stale();
        }
        var merged = merge(ranges);
        if (merged.stream().noneMatch(r -> !date.isBefore(r.from()) && !date.isAfter(r.to()))) {
            throw new OutsideSchedule(merged);
        }
        var start = Timestamp.from(date.atStartOfDay(zone).toInstant());
        var end = Timestamp.from(date.plusDays(1).atStartOfDay(zone).toInstant());
        List<String> missing = List.of();
        if (selection.highlightly()) {
            var covered = new HashSet<>(db.queryForList("""
                select e.league_id from season_evidence e join season s
                  on s.league_id=e.league_id and s.start_year=e.start_year
                where s.id=any(?::bigint[]) group by e.league_id
                having range_agg(e.confirmed_ranges) @> tstzrange(?,?, '[)')
                """,Long.class,seasons.toArray(Long[]::new),start,end));
            missing = windows.stream().filter(w -> !date.isBefore(w.range().from()) && !date.isAfter(w.range().to()))
                .map(Window::league).filter(id -> !covered.contains(id)).sorted().map(String::valueOf).toList();
        }
        var matches = db.query("""
            select f.*,l.id league_id,l.name league_name,h.name home_name,a.name away_name
            from fixture f join season s on s.id=f.season_id join league l on l.id=s.league_id
            join team h on h.id=f.home_id join team a on a.id=f.away_id
            where %s and f.season_id=any(?::bigint[]) and
              ((f.kickoff_at>=? and f.kickoff_at<?) or (f.kickoff_at is null and f.scheduled_date=?))
              and (cast(? as uuid) is null
                or exists(select from favorite_league where account_id=? and league_id=l.id)
                or exists(select from favorite_fixture where account_id=? and fixture_id=f.id)
                or exists(select from favorite_team where account_id=? and team_id in (f.home_id,f.away_id)))
            order by l.name,l.id,f.kickoff_at nulls last,f.id
            """.formatted(selection.highlightly() ? selection.fixture() : "f.provider=?"),
            (rs,n) -> match(rs),provider,seasons.toArray(Long[]::new),
            start,end,date,owner,owner,owner,owner);
        return new ApiResponse<>(matches,new ApiResponse.Meta(demo ? "DEMO":archive?"FREE":"REAL",confirmed,stale,missing));
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public ApiResponse<List<Match>> results(Instant start,Instant end,Long leagueId){
        var source=ScheduleSource.resolve(db,environment);
        var rows=db.query("""
            select f.*,l.id league_id,l.name league_name,h.name home_name,a.name away_name
            from fixture f join season s on s.id=f.season_id join league l on l.id=s.league_id
            join team h on h.id=f.home_id join team a on a.id=f.away_id
            join (select fixture_id,min(confirmed_at) first_at from football_event
              where provider=? and kind='FINISHED' group by fixture_id) x on x.fixture_id=f.id
            where %s and f.status='FINISHED' and x.first_at>? and x.first_at<=?
                and (?::bigint is null or l.id=?)
            order by x.first_at desc,f.id
            """.formatted(source.highlightly()?source.fixture():"f.provider=?"),
            (rs,n)->match(rs),source.provider(),source.provider(),Timestamp.from(start),Timestamp.from(end),leagueId,leagueId);
        return new ApiResponse<>(rows,new ApiResponse.Meta(demo?"DEMO":archive?"FREE":"REAL",end,false));
    }

    static List<DateRange> merge(List<DateRange> ranges) {
        ranges.sort(Comparator.comparing(DateRange::from));
        List<DateRange> result = new ArrayList<>();
        for (var range : ranges) {
            if (result.isEmpty() || result.getLast().to().plusDays(1).isBefore(range.from())) {
                result.add(range);
            } else if (range.to().isAfter(result.getLast().to())) {
                result.add(new DateRange(result.removeLast().from(),range.to()));
            }
        }
        return result;
    }

    public static Match match(ResultSet rs) throws SQLException {
        var kickoff = rs.getTimestamp("kickoff_at");
        return new Match(rs.getString("id"),ref(rs,"league"),rs.getString("season_id"),rs.getString("stage_id"),
            rs.getString("round"),ref(rs,"home"),ref(rs,"away"),kickoff==null ? null : kickoff.toInstant(),
            rs.getObject("scheduled_date",LocalDate.class),rs.getString("status"),null,score(rs,"goals"),
            switch (rs.getString("status")) {
                case "PENALTIES","FINISHED" -> score(rs,"pen");
                default -> null;
            });
    }

    private static Ref ref(ResultSet rs, String key) throws SQLException {
        return new Ref(rs.getString(key+"_id"),rs.getString(key+"_name"));
    }

    private static Score score(ResultSet rs, String key) throws SQLException {
        return rs.getObject("home_"+key)==null ? null : new Score(rs.getInt("home_"+key),rs.getInt("away_"+key));
    }
}
