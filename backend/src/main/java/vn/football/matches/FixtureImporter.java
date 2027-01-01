package vn.football.matches;

import java.time.*;
import java.sql.Timestamp;
import vn.football.catalog.CatalogImporter;
import vn.football.catalog.Competition;
import vn.football.ingestion.ProviderIdentity;
import vn.football.ingestion.FootballSource;
import static vn.football.ingestion.FootballSource.*;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import vn.football.ingestion.FootballClient;
import vn.football.ingestion.ImportPublisher;

@Service
@org.springframework.context.annotation.Profile("free & !real & !demo & !probe")
public class FixtureImporter {
    private final JdbcTemplate db;
    private final FootballClient client;
    private final ImportPublisher publisher;

    public FixtureImporter(JdbcTemplate db, FootballClient client, ImportPublisher publisher) {
        this.db = db;
        this.client = client;
        this.publisher = publisher;
    }

    static Status highlightlyStatus(String description) {
        return switch (description) {
            case "Not started" -> Status.SCHEDULED;
            case "Postponed" -> Status.POSTPONED;
            case "Cancelled" -> Status.CANCELLED;
            case "Suspended" -> Status.SUSPENDED;
            case "First half" -> Status.FIRST_HALF;
            case "Half time" -> Status.HALF_TIME;
            case "Second half" -> Status.SECOND_HALF;
            case "Extra time" -> Status.EXTRA_TIME;
            case "Penalties" -> Status.PENALTIES;
            case "Finished", "Finished after extra time", "Finished after penalties", "Awarded" -> Status.FINISHED;
            default -> throw new IllegalStateException("UNKNOWN_STATUS");
        };
    }

    public static Fixture normalize(JsonNode row, Competition.Verified scope) {
        long id = identifier(row.path("id"));
        if (id<=0 || identifier(row.at("/league/id"))!=scope.league().id()
                || identifier(row.at("/league/season"))!=scope.season().year()
                || !scope.league().name().equals(row.at("/league/name").asString("")))
            throw new IllegalStateException("WRONG_FIXTURE");
        var home = team(row.path("homeTeam"));
        var away = team(row.path("awayTeam"));
        if (home.id()==away.id()) throw new IllegalStateException("INVALID_TEAMS");
        String round = row.path("round").asString("");
        boolean playoff = round.equals("Final") && List.of("Germany","France").contains(scope.league().country());
        if (!playoff && !round.matches("Regular Season - [1-9][0-9]*"))
            throw new IllegalStateException("UNKNOWN_STAGE");

        var description = row.at("/state/description").asString("");
        var status = highlightlyStatus(description);
        var score = pair(row.at("/state/score/current"));
        var penalties = pair(row.at("/state/score/penalties"));
        if ((status==Status.FINISHED && score==null)
                || (description.equals("Finished after penalties") && penalties==null)
                || (penalties!=null && (score==null || (!playoff && score.home()!=score.away())
                    || (status!=Status.PENALTIES && status!=Status.FINISHED)
                    || (status==Status.FINISHED && penalties.home()==penalties.away()))))
            throw new IllegalStateException("AMBIGUOUS_SCORE");

        Instant kickoff = null;
        LocalDate day = null;
        if (row.hasNonNull("date")) {
            String date = row.path("date").asString("");
            if (date.length()==10) day = LocalDate.parse(date);
            else {
                kickoff = OffsetDateTime.parse(date).toInstant();
                day = kickoff.atZone(scope.zone()).toLocalDate();
            }
        } else if (status!=Status.POSTPONED && status!=Status.CANCELLED)
            throw new IllegalStateException("MISSING_FIXTURE_DATE");
        var finished = row.hasNonNull("finishedAt") ? OffsetDateTime.parse(row.path("finishedAt").asString()).toInstant() : null;
        if (finished!=null && (status!=Status.FINISHED || kickoff!=null && finished.isBefore(kickoff)))
            throw new IllegalStateException("INVALID_FINISH");
        return new Fixture(id,new FootballSource.Season(scope.league().id(),scope.season().year()),
            playoff ? "Relegation Round" : "Regular Season",round,home,away,kickoff,day,scope.zone(),
            status,score,penalties,finished);
    }

    private static Team team(JsonNode node) {
        long id = identifier(node.path("id"));
        if (id<=0 || !node.path("name").isString() || node.path("name").asString().isBlank())
            throw new IllegalStateException("INVALID_TEAM");
        return new Team(id,node.path("name").asString().strip());
    }

    static Score pair(JsonNode node) {
        if (node.isMissingNode() || node.isNull()) return null;
        if (!node.isString() || !node.asString().matches("[0-9]{1,3} *- *[0-9]{1,3}"))
            throw new IllegalStateException("INVALID_SCORE");
        var parts = node.asString().split(" *- *");
        return new Score(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]));
    }

    public static void saveHighlightly(JdbcTemplate db, ProviderIdentity ids, CatalogImporter.Scope scope,
                                       long run, Fixture game) {
        var kind = ProviderIdentity.Kind.FIXTURE;
        ids.bindExistingFixture(game.id(),scope.season(),scope.stages().get(game.stage()),game.round(),
            scope.teams().get(game.home().id()),scope.teams().get(game.away().id()),game.kickoff());
        Long internal = ids.internal(kind,HIGHLIGHTLY,game.id());
        LocalDate day = game.scheduledDate();
        if (day==null && internal!=null)
            day = db.queryForObject("select scheduled_date from fixture where id=?",LocalDate.class,internal);
        if (day==null) throw new IllegalStateException("MISSING_FIXTURE_DATE");
        var score = game.score();
        var pen = game.penalties();
        // Preserve the original owner columns for previously mapped fixtures.
        String sql = internal==null ? """
            insert into fixture(season_id,stage_id,round,home_id,away_id,kickoff_at,scheduled_date,schedule_zone,
                status,home_goals,away_goals,home_pen,away_pen,finished_at,schedule_import,provider,external_id)
            values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'highlightly',?) returning id
            """ : """
            update fixture set season_id=?,stage_id=?,round=?,home_id=?,away_id=?,kickoff_at=?,scheduled_date=?,
                schedule_zone=?,status=?,home_goals=?,away_goals=?,home_pen=?,away_pen=?,finished_at=?,schedule_import=?
            where id=? returning id
            """;
        long id = db.queryForObject(sql,Long.class,scope.season(),scope.stages().get(game.stage()),game.round(),
            scope.teams().get(game.home().id()),scope.teams().get(game.away().id()),
            game.kickoff()==null ? null : Timestamp.from(game.kickoff()),day,game.zone().getId(),game.status().name(),
            score==null ? null : score.home(),score==null ? null : score.away(),
            pen==null ? null : pen.home(),pen==null ? null : pen.away(),
            game.finishedAt()==null ? null : Timestamp.from(game.finishedAt()),run,internal==null ? game.id() : internal);
        if (internal==null) ids.bind(kind,HIGHLIGHTLY,game.id(),id,"/matches fixture");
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
            current ? 0 : 1, vn.football.ingestion.FootballSource.ARCHIVE);
        FootballClient.syncIndependent(client,seasons,season -> {
            long run = publisher.begin("fixtures:" + season.id());
            try {
                var response = client.get("fixtures", Map.of("league",season.league(),"season",season.year()));
                var rows=validatedRows(response,season.league(),season.year());
                publisher.stage(run,1,1,response.path("response").toString());
                publisher.publishChecked(run,null,(pages,duplicate) -> {
                    var active=publisher.activeTeamIds(season.id());
                    for (var row:rows) {
                        if (!active.contains(row.home()) || !active.contains(row.away()))
                            throw new IllegalStateException("INACTIVE_TEAM");
                    }
                    Long playoff=null;
                    if (rows.stream().anyMatch(FixtureRow::playoff)) {
                        playoff=db.queryForObject("""
                            insert into stage(season_id,name,has_table) values(?,'Relegation Round',false)
                            on conflict(season_id,name,group_code) do update set has_table=false returning id
                            """,Long.class,season.id());
                    }
                    if (!duplicate || playoff!=null) for (var row:rows)
                        save(season,row,row.playoff()?playoff:season.stage());
                });
            } catch (RuntimeException e) {
                publisher.fail(run);
                throw e;
            }
        });
    }

    public record FixtureRow(long id,long home,long away,String code,String round,OffsetDateTime date,Result score) {
        boolean playoff() { return round!=null && round.startsWith("Relegation Round"); }
    }

    public static List<FixtureRow> validatedRows(JsonNode body,int league,int year) {
        var rows=body.path("response");
        var paging=body.path("paging");
        if (!rows.isArray() || (body.has("paging") && (!singlePage(paging.path("current"))
                || !singlePage(paging.path("total")))) || (body.has("results")
                && (!body.path("results").isIntegralNumber() || body.path("results").asLong()!=rows.size()))) {
            throw new IllegalStateException("INCOMPLETE_FIXTURES");
        }
        if (rows.isEmpty()) throw new IllegalStateException("MISSING_SCHEDULE");
        var ids=new HashSet<Long>();
        var parsed=new ArrayList<FixtureRow>();
        for (var row:rows) {
            var id=row.at("/fixture/id");
            if (!id.isIntegralNumber() || !id.canConvertToLong() || id.asLong()<=0)
                throw new IllegalStateException("INVALID_FIXTURE_ID");
            if (!ids.add(id.asLong())) throw new IllegalStateException("DUPLICATE_FIXTURE");
            if (identifier(row.at("/league/id"))!=league || identifier(row.at("/league/season"))!=year)
                throw new IllegalStateException("WRONG_FIXTURE");
            long home=identifier(row.at("/teams/home/id")), away=identifier(row.at("/teams/away/id"));
            if (home<=0 || away<=0 || home==away) throw new IllegalStateException("INVALID_TEAMS");
            var date=row.at("/fixture/date");
            if (!date.isString() || date.asString().isBlank()) throw new IllegalStateException("MISSING_FIXTURE_DATE");
            OffsetDateTime kickoff;
            try {
                kickoff=OffsetDateTime.parse(date.asString());
            } catch (java.time.format.DateTimeParseException invalid) {
                throw new IllegalStateException("INVALID_FIXTURE_DATE",invalid);
            }
            String code=row.at("/fixture/status/short").asString("");
            parsed.add(new FixtureRow(id.asLong(),home,away,code,row.at("/league/round").asString(null),
                kickoff,result(row,code)));
        }
        return parsed;
    }

    private static long identifier(JsonNode node) {
        return node.isIntegralNumber() && node.canConvertToLong() ? node.asLong() : -1;
    }

    private static boolean singlePage(JsonNode value) {
        return value.isIntegralNumber() && value.asLong()==1;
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

    private static Result result(JsonNode row,String code) {
        var score=row.path("goals");
        var extra=row.at("/score/extratime");
        // A two-leg tie can be level on aggregate even when this match is not.
        boolean aggregate=code.equals("PEN") && row.at("/league/round").asString("").startsWith("Relegation Round");
        if (code.equals("PEN") && !aggregate) score=extra.hasNonNull("home") ? extra : row.at("/score/fulltime");
        var penalties=code.equals("P") || code.equals("PEN") ? row.at("/score/penalty") : null;
        Integer home=goals(score,"home"), away=goals(score,"away");
        Integer ph=penalties==null?null:goals(penalties,"home");
        Integer pa=penalties==null?null:goals(penalties,"away");
        if (code.equals("FT") || code.equals("AET")) {
            if (home==null) throw new IllegalStateException("MISSING_HOME_GOALS");
            if (away==null) throw new IllegalStateException("MISSING_AWAY_GOALS");
        }
        if ("FINISHED".equals(status(code)) && (home==null || away==null ||
                (code.equals("PEN") && ((!aggregate && !home.equals(away)) || ph==null || pa==null || ph.equals(pa))))) {
            throw new IllegalStateException("INVALID_FINAL_SCORE");
        }
        return new Result(home,away,ph,pa);
    }

    private void save(Season season, FixtureRow row,long stage) {
        var date=row.date();
        var result=row.score();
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
            """, vn.football.ingestion.FootballSource.ARCHIVE,row.id(),season.id(),stage,row.round(),
            row.code().equals("TBD") ? null : date,date.toLocalDate(),date.getOffset().toString(),status(row.code()),
            result.home(),result.away(),result.homePen(),result.awayPen(),
            vn.football.ingestion.FootballSource.ARCHIVE,row.home(),row.away());
        if (changed!=1) throw new IllegalStateException("UNKNOWN_TEAM");
    }
}
