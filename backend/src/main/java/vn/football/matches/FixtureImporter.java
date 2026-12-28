package vn.football.matches;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import vn.football.ingestion.FootballClient;
import vn.football.ingestion.ImportPublisher;

@Service
public class FixtureImporter {
    private final JdbcTemplate db;
    private final FootballClient client;
    private final ImportPublisher publisher;

    public FixtureImporter(JdbcTemplate db, FootballClient client, ImportPublisher publisher) {
        this.db = db;
        this.client = client;
        this.publisher = publisher;
    }

    record Season(long id, int league, int year, long stage) {}

    public void refresh(boolean current) {
        var seasons = db.query("""
            select s.id,l.external_id,s.start_year,g.id from league l
            join season c on c.league_id=l.id and c.is_current
            join season s on s.league_id=l.id and s.start_year=c.start_year-?
            join stage g on g.season_id=s.id and g.name='Regular Season' and g.group_code='ALL'
            left join publication p on p.provider=l.provider and p.scope='fixtures:'||s.id
            where l.provider=? order by p.confirmed_at nulls first,l.id
            """, (rs,n) -> new Season(rs.getLong(1),rs.getInt(2),rs.getInt(3),rs.getLong(4)),
            current ? 0 : 1, ImportPublisher.PROVIDER);
        FootballClient.syncIndependent(client,seasons,season -> {
            long run = publisher.begin("fixtures:" + season.id());
            try {
                var response = client.get("fixtures", Map.of("league",season.league(),"season",season.year()));
                var rows = response.path("response");
                if (!rows.isArray() || rows.isEmpty() || response.at("/paging/total").asInt(1) != 1
                        || response.path("results").asInt(rows.size()) != rows.size()) {
                    throw new IllegalStateException("INCOMPLETE_FIXTURES");
                }
                var ids=new HashSet<Long>();
                for (var row:rows) {
                    if (!ids.add(row.at("/fixture/id").asLong())) throw new IllegalStateException("DUPLICATE_FIXTURE");
                }
                publisher.stage(run,1,1,rows.toString());
                publisher.publish(run,null,pages -> rows.forEach(row -> save(season,row)));
            } catch (RuntimeException e) {
                publisher.fail(run);
                throw e;
            }
        });
    }

    static String status(String code) {
        return switch (code) {
            case "TBD","NS" -> "SCHEDULED";
            case "PST" -> "POSTPONED";
            case "CANC","ABD" -> "CANCELLED";
            case "1H" -> "FIRST_HALF";
            case "HT","BT" -> "HALF_TIME";
            case "2H" -> "SECOND_HALF";
            case "ET" -> "EXTRA_TIME";
            case "P" -> "PENALTIES";
            case "SUSP","INT" -> "SUSPENDED";
            case "FT","AET","PEN","AWD","WO" -> "FINISHED";
            default -> throw new IllegalStateException("UNKNOWN_STATUS");
        };
    }

    private static Integer goals(JsonNode score, String side) {
        var value = score.path(side);
        if (value.isMissingNode() || value.isNull()) return null;
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.asInt(-1)<0) throw new IllegalStateException("INVALID_GOALS");
        return value.asInt();
    }

    public record Result(Integer home,Integer away,Integer homePen,Integer awayPen) {}

    public static Result result(JsonNode row) {
        String code=row.at("/fixture/status/short").asString("");
        var score=row.path("goals");
        var extra=row.at("/score/extratime");
        if (code.equals("PEN")) score=extra.hasNonNull("home") ? extra : row.at("/score/fulltime");
        var penalties=code.equals("P") || code.equals("PEN") ? row.at("/score/penalty") : null;
        Integer home=goals(score,"home"), away=goals(score,"away");
        Integer ph=penalties==null?null:goals(penalties,"home");
        Integer pa=penalties==null?null:goals(penalties,"away");
        if ("FINISHED".equals(status(code)) && (home==null || away==null ||
                (code.equals("PEN") && (!home.equals(away) || ph==null || pa==null || ph.equals(pa))))) {
            throw new IllegalStateException("INVALID_FINAL_SCORE");
        }
        return new Result(home,away,ph,pa);
    }

    void save(Season season, JsonNode row) {
        long id = row.at("/fixture/id").asLong();
        if (id<=0 || row.at("/league/id").asInt()!=season.league()
                || row.at("/league/season").asInt()!=season.year()) throw new IllegalStateException("WRONG_FIXTURE");
        String code = row.at("/fixture/status/short").asString("");
        var date = OffsetDateTime.parse(row.at("/fixture/date").asString());
        var result=result(row);
        int changed = db.update("""
            insert into fixture(provider,external_id,season_id,stage_id,round,home_id,away_id,kickoff_at,
                scheduled_date,schedule_zone,status,home_goals,away_goals,home_pen,away_pen)
            select ?,?,?,?,?,h.id,a.id,?,?,?,?,?,?,?,? from team h join team a on a.provider=h.provider
            where h.provider=? and h.external_id=? and a.external_id=?
            on conflict(provider,external_id) do update set season_id=excluded.season_id,stage_id=excluded.stage_id,
                round=excluded.round,home_id=excluded.home_id,away_id=excluded.away_id,kickoff_at=excluded.kickoff_at,
                scheduled_date=excluded.scheduled_date,schedule_zone=excluded.schedule_zone,status=excluded.status,
                home_goals=excluded.home_goals,away_goals=excluded.away_goals,
                home_pen=excluded.home_pen,away_pen=excluded.away_pen
            """, ImportPublisher.PROVIDER,id,season.id(),season.stage(),row.at("/league/round").asString(null),
            code.equals("TBD") ? null : date,date.toLocalDate(),date.getOffset().toString(),status(code),
            result.home(),result.away(),result.homePen(),result.awayPen(),
            ImportPublisher.PROVIDER,row.at("/teams/home/id").asLong(),row.at("/teams/away/id").asLong());
        if (changed!=1) throw new IllegalStateException("UNKNOWN_TEAM");
    }
}
