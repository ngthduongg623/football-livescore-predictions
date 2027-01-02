package vn.football.ingestion;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.json.JsonMapper;
import vn.football.catalog.Competition;
import vn.football.catalog.PlayerImporter;
import vn.football.matches.FixtureImporter;
import vn.football.standings.StandingsImporter;

@Component
@Profile("coverage & free & !demo & !real & !probe")
public class CoverageRunner implements ApplicationRunner {
    @org.springframework.beans.factory.annotation.Value("${football.report-dir:target}")
    private String reportDir="target";
    private final FootballClient client;
    private final JsonMapper json;

    public CoverageRunner(FootballClient client, JsonMapper json) {
        this.client = client;
        this.json = json;
    }

    record Report(boolean passed, List<Map<String,Object>> rows) {}

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Report report = check();
        var file = Path.of(reportDir,client.archive()?"free-coverage.json":"coverage-report.json");
        Files.createDirectories(file.getParent());
        json.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), report);
        if (!report.passed()) {
            var reasons = report.rows().stream().map(row -> row.get("error"))
                .filter(Objects::nonNull).distinct().toList();
            throw new IllegalStateException("Coverage failed " + reasons + ": " + file);
        }
    }

    Report check() {
        List<Map<String,Object>> rows = new ArrayList<>();
        String statusError = null;
        try {
            client.get("status", Map.of());
        } catch (RuntimeException e) {
            statusError = reason(e);
        }
        for (var competition : Competition.SUPPORTED) {
            List<Competition.Season> seasons = List.of();
            String problem = statusError;
            if (problem == null) {
                try {
                    seasons = competition.seasons(client);
                } catch (RuntimeException e) {
                    problem = reason(e);
                }
            }
            for (int index = 0; index < 2; index++) {
                Map<String,Object> row = new LinkedHashMap<>();
                rows.add(row);
                row.put("league", competition.name());
                row.put("leagueId", competition.id());
                row.put("period", client.archive() ? "archive" : index == 0 ? "current" : "previous");
                row.put("checkedAt", Instant.now().toString());
                if (problem != null) {
                    row.put("error", problem);
                    continue;
                }
                var season = seasons.get(index);
                row.put("season", season.year());
                row.put("coverage", season.coverage());
                try {
                    inspect(competition.id(), season.year(), row);
                } catch (RuntimeException e) {
                    row.put("error", reason(e));
                }
            }
        }
        return new Report(!client.archive() && rows.size() == 10 && rows.stream().noneMatch(r -> r.containsKey("error")), rows);
    }

    private String reason(RuntimeException e) {
        if (e instanceof IllegalStateException && e.getMessage() != null && e.getMessage().matches("[A-Z_]+")) {
            return e.getMessage();
        }
        return "INVALID_DATA";
    }

    private void inspect(int league, int year, Map<String,Object> row) {
        var params = Map.of("league", league, "season", year);
        var table=client.get("standings",params);
        JsonNode standings;
        try {
            standings=StandingsImporter.validatedRows(table,league,year);
        } catch (IllegalStateException | DateTimeParseException invalid) {
            throw new IllegalStateException("MISSING_STANDINGS",invalid);
        }
        var leader=standings.valueStream().filter(r -> r.path("rank").asInt()==1)
            .findFirst().orElseThrow(() -> new IllegalStateException("MISSING_STANDINGS"));
        row.put("standingsAt", leader.get("update"));
        var fixtures=FixtureImporter.validatedRows(client.get("fixtures",params),league,year);
        inspectFixtures(fixtures,row);
        if (row.containsKey("error")) return;
        var first = playerPage(league, year, 1);
        int total = first.at("/paging/total").asInt();
        row.put("playerPages", total);
        row.put("lastPageAccessible", false);
        var last = total == 1 ? first : playerPage(league, year, total);
        if (last.at("/paging/total").asInt() != total) throw new IllegalStateException("PAGING_CHANGED");
        row.put("lastPageAccessible", true);
        Set<String> issues = new LinkedHashSet<>();
        if (player(first, league, year, row, issues) || player(last, league, year, row, issues)) return;
        for (int page = 2; page < total; page++) {
            if (player(playerPage(league, year, page), league, year, row, issues)) return;
        }
        if (issues.isEmpty()) issues.add("MISSING_PLAYER");
        reportIssues(row, issues);
    }

    private void reportIssues(Map<String,Object> row, Set<String> issues) {
        row.put("issues", List.copyOf(issues));
        row.put("error", issues.iterator().next());
    }

    private static int count(JsonNode value) {
        return value.isIntegralNumber() && value.canConvertToInt() ? value.asInt() : -1;
    }

    private void inspectFixtures(List<FixtureImporter.FixtureRow> fixtures, Map<String,Object> row) {
        Set<String> issues = new LinkedHashSet<>();
        for (var match : fixtures) {
            if (!Set.of("FT","AET","PEN").contains(match.code())) continue;
            int id=Math.toIntExact(match.id());
            int homeId=Math.toIntExact(match.home());
            int awayId=Math.toIntExact(match.away());
            Set<String> invalid = new LinkedHashSet<>();
            var score=match.score();
            if (client.archive() && !client.hasDetails(id)) continue;
            var events = client.get("fixtures/events", Map.of("fixture", id)).path("response");
            if (!events.isArray() || events.isEmpty()) invalid.add("MISSING_EVENTS");
            for (var event : events) {
                var type = event.path("type");
                if (!type.isString() || type.asString().isBlank()) invalid.add("MISSING_EVENT_TYPE");
                if (count(event.at("/time/elapsed")) < 0) invalid.add("INVALID_EVENT_MINUTE");
                int team = count(event.at("/team/id"));
                if (team != homeId && team != awayId) invalid.add("INVALID_EVENT_TEAM");
            }
            if (!invalid.isEmpty()) {
                issues.addAll(invalid);
                continue;
            }
            var stats = client.get("fixtures/statistics", Map.of("fixture", id)).path("response");
            var home = shots(stats, homeId, "HOME", invalid);
            var away = shots(stats, awayId, "AWAY", invalid);
            if (!invalid.isEmpty()) {
                issues.addAll(invalid);
                continue;
            }
            row.put("fixtureId", id);
            row.put("fixtureDate", match.date().toInstant().toString());
            row.put("homeId", homeId);
            row.put("awayId", awayId);
            row.put("goals",Map.of("home",score.home(),"away",score.away()));
            if (score.homePen()!=null) row.put("penalties",Map.of("home",score.homePen(),"away",score.awayPen()));
            row.put("eventCount", events.size());
            row.put("home", home);
            row.put("away", away);
            return;
        }
        if (issues.isEmpty()) issues.add("MISSING_RESULT");
        reportIssues(row, issues);
    }

    private JsonNode playerPage(int league, int year, int page) {
        var result = client.get("players", Map.of("league", league, "season", year, "page", page));
        if (result.at("/paging/current").asInt() != page || result.at("/paging/total").asInt() < page
                || result.path("response").isEmpty()) throw new IllegalStateException("INCOMPLETE_PAGES");
        PlayerImporter.validatedPage(result);
        return result;
    }

    private boolean matches(JsonNode data, int league, int year) {
        return data.path("id").asInt() == league && data.path("season").asInt() == year;
    }

    private boolean player(JsonNode page, int league, int year, Map<String,Object> row, Set<String> issues) {
        for (var player : page.path("response")) {
            for (var stats : player.path("statistics")) {
                if (!matches(stats.path("league"), league, year)) continue;
                Set<String> invalid = new LinkedHashSet<>();
                if (count(player.at("/player/id")) <= 0) invalid.add("MISSING_PLAYER_ID");
                if (count(stats.at("/team/id")) <= 0) invalid.add("MISSING_PLAYER_TEAM");
                if (count(stats.at("/games/appearences")) < 0) invalid.add("MISSING_APPEARANCES");
                if (count(stats.at("/goals/total")) < 0) invalid.add("MISSING_PLAYER_GOALS");
                if (!invalid.isEmpty()) {
                    issues.addAll(invalid);
                    continue;
                }
                row.put("playerId", player.at("/player/id"));
                row.put("teamId", stats.at("/team/id"));
                row.put("appearances", stats.at("/games/appearences"));
                row.put("goalsScored", stats.at("/goals/total"));
                return true;
            }
        }
        return false;
    }

    private Map<String,Integer> shots(JsonNode stats, int team, String label, Set<String> invalid) {
        Map<String,Integer> values = new HashMap<>();
        for (var side : stats) {
            if (count(side.at("/team/id")) != team) continue;
            for (var stat : side.path("statistics")) {
                String name = stat.path("type").asString();
                int value = count(stat.path("value"));
                if (value >= 0 && ("Total Shots".equals(name) || "Shots on Goal".equals(name))) {
                    values.put(name, value);
                }
            }
        }
        if (!values.containsKey("Total Shots")) invalid.add("MISSING_" + label + "_TOTAL_SHOTS");
        if (!values.containsKey("Shots on Goal")) invalid.add("MISSING_" + label + "_SHOTS_ON_GOAL");
        if (values.size() == 2 && values.get("Shots on Goal") > values.get("Total Shots")) {
            invalid.add("INVALID_" + label + "_SHOTS");
        }
        return values;
    }

    @Component("highlightlyCoverage")
    @Profile("coverage & !real & !free & !demo & !probe")
    static final class Highlightly implements ApplicationRunner {
        private final org.springframework.jdbc.core.JdbcTemplate db;
        private final org.springframework.core.env.Environment env;
        private final HighlightlyClient client;
        private final RequestBudget budget;
        private final ProviderSwitch service;
        private final JsonMapper json;
        private final CoverageGate gate;
        private final Path dir;

        Highlightly(org.springframework.jdbc.core.JdbcTemplate db,org.springframework.core.env.Environment env,
                HighlightlyClient client,RequestBudget budget,org.springframework.transaction.PlatformTransactionManager manager,
                JsonMapper json) {
            this.db=db; this.env=env; this.client=client; this.budget=budget; this.json=json;
            service=new ProviderSwitch(db,manager,json);
            gate=new CoverageGate(json);
            dir=Path.of(env.getProperty("football.report-dir","target"));
        }

        private String reason(Exception failure) {
            String code=String.valueOf(failure.getMessage());
            return code.matches("[A-Z_]{2,64}")?code:"INVALID_DATA";
        }

        private void write(UUID run,ObjectNode report) throws Exception {
            Files.createDirectories(dir);
            for(String name:List.of("coverage-"+run+".json","coverage-report.json")) {
                var tmp=Files.createTempFile(dir,"coverage-", ".tmp");
                try {
                    json.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(),report);
                    Files.move(tmp,dir.resolve(name),java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } finally { Files.deleteIfExists(tmp); }
            }
        }

        @Override public void run(ApplicationArguments args) throws Exception {
            String value=env.getProperty("football.coverage.run-id","");
            boolean missing=env.getProperty("HIGHLIGHTLY_API_KEY","").isBlank();
            boolean valid=value.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
            UUID run=valid?UUID.fromString(value):UUID.randomUUID();
            String error=missing?"MISSING_KEY":!valid?"COVERAGE_RUN_ID_REQUIRED":null;
            var report=gate.empty(run,Instant.now(),budget.remaining(),error==null?"PENDING":error);
            UUID batch=null;
            if (error==null) {
                if (db.queryForObject("select exists(select from coverage_run where run_id=?)",Boolean.class,run))
                    throw new IllegalStateException("RUN_ID_USED");
                try {
                    String resume=env.getProperty("football.coverage.resume","");
                    UUID requested=resume.isBlank()?UUID.randomUUID():UUID.fromString(resume);
                    if (resume.isBlank()) service.prepare(requested);
                    try(var work=service.open(requested)) {
                        batch=requested;
                        report.put("batchId",batch.toString());
                        evaluate(report,work,batch);
                        service.ensureBase(batch);
                    }
                } catch(Exception failure) { error=reason(failure); }
            }
            Instant end=Instant.now();
            boolean passed=error==null;
            for(var item:report.path("rows")) {
                var row=(ObjectNode)item;
                if (error!=null && "PENDING".equals(row.path("error").asString(""))) row.put("error",error);
                if (row.hasNonNull("error")) passed=false;
            }
            var quota=budget.snapshot();
            report.put("checkedAt",end.toString()).put("remaining",quota.remaining()).put("passed",passed);
            report.set("quota",json.valueToTree(quota));
            if(client.lastQuota()!=null) report.set("providerQuota",json.valueToTree(client.lastQuota()));
            if (passed) {
                try { gate.validate(report,run,end); }
                catch(RuntimeException invalid) {
                    error=reason(invalid);
                    report.put("passed",false);
                    for(var row:report.path("rows")) for(var name:CoverageGate.KEYS) {
                        var item=(ObjectNode)row.path("checks").path(name);
                        try {
                            CoverageGate.validateEvidence(row,name,item.path("evidence"));
                            var fetched=Instant.parse(item.path("fetchedAt").asString());
                            var expiry=Instant.parse(item.path("expiresAt").asString());
                            if(!expiry.isAfter(end)) throw new IllegalStateException("EXPIRED_EVIDENCE");
                            if(fetched.isAfter(end)) throw new IllegalStateException("FUTURE_EVIDENCE");
                            if(expiry.isAfter(fetched.plus(CoverageGate.ttl(row,name)))) throw new IllegalStateException("INVALID_TTL");
                        } catch(RuntimeException cause) {
                            item.put("status","FAIL").put("error",reason(cause));
                            ((ObjectNode)row).put("error",reason(cause));
                        }
                    }
                }
            }
            if (error!=null) report.put("error",error);
            service.record(run,batch,report);
            write(run,report);
            if (!report.path("passed").asBoolean()) throw new IllegalStateException(error==null?"COVERAGE_INCOMPLETE":error);
        }

        private Map<String,JsonNode> registrations(ObjectNode report) {
            var proofs=new HashMap<String,JsonNode>();
            for(var item:report.path("rows")) {
                var row=(ObjectNode)item;
                int league=row.path("leagueId").asInt(),year=row.path("season").asInt();
                var file=dir.resolve("registrations").resolve(league+"-"+year+".json");
                try {
                    if (Files.notExists(file)) {
                        proofs.put(league+"/"+year,null);
                        continue;
                    }
                    var proof=json.readTree(file.toFile());
                    vn.football.catalog.HighlightlyRoster.preflight(league,year,proof,CoverageGate.ttl(row,"roster"));
                    proofs.put(league+"/"+year,proof);
                } catch(Exception e) {
                    fail(row,"roster",reason(e));
                }
            }
            if(proofs.size()!=report.path("rows").size()) throw new IllegalStateException("REGISTRATION_INCOMPLETE");
            return proofs;
        }

        private void evaluate(ObjectNode report,ProviderSwitch.Work work,UUID batch) throws Exception {
            var proofs=registrations(report);
            var stage=work.db();
            var cache=new CoverageProgress(db,batch,json,client);
            var publisher=new ImportPublisher(stage,work.manager(),"highlightly");
            var ids=new ProviderIdentity(stage);
            bindIdentities(stage,ids);
            var input=new HighlightlyImport(stage,publisher,ids,cache,json);
            var schedule=new HighlightlySchedule(stage,publisher,ids,cache,json);
            var config=json.createArrayNode();
            var fetched=new HashMap<String,Instant>();
            var boundary=new HashMap<String,Instant>();
            String stopped=null;
            for(var league:gate.config) {
                int id=league.path("leagueId").asInt();
                var rows=report.path("rows").valueStream().filter(r->r.path("leagueId").asInt()==id).toList();
                try {
                    if (league.path("years").valueStream().anyMatch(y->!"OBSERVED".equals(y.path("status").asString(""))))
                        throw new IllegalStateException("UNVERIFIED_SEASON");
                    if (stopped!=null) throw new IllegalStateException(stopped);
                    cache.start(java.time.Duration.ofDays(7));
                    var source=cache.all("leagues",Map.of("countryName",league.path("country").asString()));
                    var observed=cache.oldest;
                    for(var scope:Competition.verify(league,source)) {
                        var year=scope.season().year();
                        cache.start(java.time.Duration.ofDays(scope.season().current()?1:7));
                        var games=cache.all("matches",Map.of("leagueId",id,"season",year));
                        if (games.isEmpty()) throw new IllegalStateException("MISSING_SCHEDULE");
                        for(var game:games) FixtureImporter.normalize(game,scope);
                        fetched.put(id+"/"+year,cache.oldest);
                        boundary.put(id+"/"+year,earlier(scope.verifiedAt().plus(java.time.Duration.ofDays(30)),
                            observed.plus(java.time.Duration.ofDays(7))));
                    }
                    config.add(league);
                } catch(RuntimeException failure) {
                    String code=reason(failure);
                    if (Set.of("AUTH","PLAN_RESTRICTION","QUOTA","UPSTREAM","TIMEOUT").contains(code)) stopped=code;
                    for(var row:rows) fail((ObjectNode)row,"schedule",code);
                }
            }
            if ("QUOTA".equals(stopped)) throw new IllegalStateException(stopped);
            if (config.isEmpty()) return;
            cache.start(java.time.Duration.ofDays(7));
            schedule.refresh(config,Instant.now());
            for(var item:report.path("rows")) {
                var row=(ObjectNode)item;
                if (!"PENDING".equals(row.path("error").asString(""))) continue;
                int league=row.path("leagueId").asInt(),year=row.path("season").asInt();
                String pair=league+"/"+year;
                long season=stage.queryForObject("""
                    select s.id from season s join league_source l on l.internal_id=s.league_id
                    where l.provider='highlightly' and l.external_id=? and s.start_year=?
                    """,Long.class,league,year);
                row.putNull("error");
                try {
                    var games=stage.queryForList("""
                        select f.id,x.external_id as match_id,h.external_id as home_id,a.external_id as away_id,
                               f.kickoff_at,f.home_goals,f.away_goals from fixture f
                        join publication p on p.import_id=f.schedule_import and p.provider='highlightly'
                        join fixture_source x on x.internal_id=f.id and x.provider=p.provider
                        join team_source h on h.internal_id=f.home_id and h.provider=p.provider
                        join team_source a on a.internal_id=f.away_id and a.provider=p.provider
                        where f.season_id=? and f.status='FINISHED' and f.kickoff_at is not null
                        order by f.kickoff_at desc,f.id
                        """,season);
                    if (games.isEmpty()) throw new IllegalStateException("NO_RESULT");
                    for(var game:games) game.put("kickoff_at",((java.sql.Timestamp)game.get("kickoff_at")).toInstant().toString());
                    var at=fetched.get(pair);
                    gate.pass(row,"schedule",at,earlier(boundary.get(pair),at.plus(CoverageGate.ttl(row,"schedule"))),games.getFirst());
                    checkTable(input,cache,row,season,league);
                    stopOnQuota(row);
                    checkDetail(input,cache,row,games);
                    stopOnQuota(row);
                    checkPlayers(input,cache,row,season,proofs.get(pair));
                    stopOnQuota(row);
                    if(!row.hasNonNull("error")) {
                        try { new HighlightlySnapshot(stage,batch,json).verify(row); }
                        catch(RuntimeException mismatch) { row.put("error","SNAPSHOT_MISMATCH"); }
                    }
                } catch(Exception e) {
                    if ("QUOTA".equals(row.path("error").asString(""))) throw e;
                    fail(row,"schedule",reason(e));
                }
                row.put("checkedAt",Instant.now().toString());
            }
        }

        private void stopOnQuota(ObjectNode row) {
            if ("QUOTA".equals(row.path("error").asString(""))) throw new IllegalStateException("QUOTA");
        }

        private void bindIdentities(org.springframework.jdbc.core.JdbcTemplate stage,ProviderIdentity ids) throws Exception {
            var file=dir.resolve("identities.json");
            if (Files.isRegularFile(file)) for(var binding:json.readTree(file.toFile())) {
                var kind=ProviderIdentity.Kind.valueOf(binding.path("kind").asString());
                if (kind==ProviderIdentity.Kind.FIXTURE) throw new IllegalStateException("UNVERIFIED_FIXTURE");
                long internal=HighlightlyImport.id(binding.path("internal"));
                if (ids.external(kind,"api-football",internal)==null) throw new IllegalStateException("UNKNOWN_ID");
                ids.bind(kind,"highlightly",HighlightlyImport.id(binding.path("external")),internal,binding.path("evidence").asString(""));
            }
            for(var league:gate.config) {
                var old=Competition.SUPPORTED.stream().filter(l->l.name().equals(league.path("name").asString())
                    && l.country().equals(league.path("country").asString())).findFirst().orElseThrow();
                Long internal=ids.internal(ProviderIdentity.Kind.LEAGUE,"api-football",old.id());
                if(internal!=null) ids.bind(ProviderIdentity.Kind.LEAGUE,"highlightly",league.path("leagueId").asLong(),
                    internal,"verified country and competition IDs");
            }
            if(stage.queryForObject("""
                select exists(select from team t join participation p on p.team_id=t.id
                    join season s on s.id=p.season_id join league_source l on l.internal_id=s.league_id
                    where t.provider='api-football' and p.active and l.provider='highlightly'
                    and not exists(select from team_source a where a.internal_id=t.id and a.provider='highlightly'))
                """,Boolean.class)) throw new IllegalStateException("TEAM_LINKS_REQUIRED");
        }

        private static Instant earlier(Instant a,Instant b) { return a.isBefore(b)?a:b; }

        private void fail(ObjectNode row,String name,String code) {
            row.put("error",code).put("checkedAt",Instant.now().toString());
            ((ObjectNode)row.path("checks").path(name)).put("status",Set.of("QUOTA","REGISTRATION_REQUIRED","UNVERIFIED_SEASON")
                .contains(code)?"NOT_CHECKED":"FAIL").put("error",code);
        }

        private void checkTable(HighlightlyImport input,CoverageProgress cache,ObjectNode row,long season,int league) {
            try {
                cache.start(CoverageGate.ttl(row,"standings"));
                new StandingsImporter.Highlightly(input).refresh(season,Instant.now());
                var facts=input.db().queryForMap("""
                    select b.id,count(*) teams from table_snapshot b join table_row t on t.snapshot_id=b.id
                    join stage g on g.id=b.stage_id join publication p on p.scope='standings:'||g.id
                    join import_run r on r.id=b.import_id and r.scope=p.scope and r.provider=p.provider
                    join import_run active on active.id=p.import_id and active.batch_id=r.batch_id
                    where g.season_id=? and p.provider='highlightly' and r.status='SUCCEEDED'
                    group by b.id order by b.published_at desc,b.id desc limit 1
                    """,season);
                if (((Number)facts.get("teams")).intValue()!=(league==67162 || league==52695?18:20))
                    throw new IllegalStateException("INCOMPLETE_TABLE");
                gate.pass(row,"standings",cache.oldest,cache.oldest.plus(CoverageGate.ttl(row,"standings")),facts);
            } catch(RuntimeException e) { fail(row,"standings",reason(e)); }
        }

        private void checkDetail(HighlightlyImport input,CoverageProgress cache,ObjectNode row,List<Map<String,Object>> games) {
            try {
                var details=new vn.football.matches.MatchDetailImporter.Highlightly(input);
                var attempts=((ObjectNode)row.path("checks").path("details")).putArray("attempts");
                for(var game:games.stream().limit(2).toList()) {
                    cache.start(CoverageGate.ttl(row,"details"));
                    long id=((Number)game.get("id")).longValue();
                    var sample=attempts.addObject().put("matchId",((Number)game.get("match_id")).longValue());
                    if (!details.refresh(id,Instant.now())) {
                        var missing=sample.putArray("missing");
                        var values=input.db().queryForMap("""
                            select exists(select from match_event where fixture_id=f.id) events,
                            h.shots home_shots,h.shots_on_target home_target,a.shots away_shots,a.shots_on_target away_target
                            from fixture f left join match_stats h on h.fixture_id=f.id and h.team_id=f.home_id
                            left join match_stats a on a.fixture_id=f.id and a.team_id=f.away_id where f.id=?
                            """,id);
                        if (!Boolean.TRUE.equals(values.get("events"))) missing.add("events");
                        for(String field:List.of("home_target","away_target"))
                            if(values.get(field)==null) missing.add(field);
                        continue;
                    }
                    var shots=input.db().queryForMap("""
                        select f.id,h.shots home_shots,h.shots_on_target home_target,
                            a.shots away_shots,a.shots_on_target away_target from fixture f
                        join match_stats h on h.fixture_id=f.id and h.team_id=f.home_id
                        join match_stats a on a.fixture_id=f.id and a.team_id=f.away_id where f.id=?
                        """,id);
                    shots.put("matchId",game.get("match_id"));
                    gate.pass(row,"details",cache.oldest,cache.oldest.plus(CoverageGate.ttl(row,"details")),shots);
                    return;
                }
                throw new IllegalStateException("INCOMPLETE_DETAIL");
            } catch(RuntimeException e) { fail(row,"details",reason(e)); }
        }

        private void checkPlayers(HighlightlyImport input,CoverageProgress cache,ObjectNode row,long season,JsonNode proof) {
            try {
                var ttl=CoverageGate.ttl(row,"roster");
                cache.start(ttl);
                var importer=new PlayerImporter.Highlightly(input,new vn.football.catalog.HighlightlyRoster(input));
                Instant at;
                if (proof==null) {
                    importer.refreshMatch(season);
                    at=cache.oldest;
                } else {
                    at=Instant.parse(proof.path("through").asString());
                    for(var team:proof.path("teams")) for(var notice:team.path("notices"))
                        at=earlier(at,Instant.parse(notice.path("fetchedAt").asString()));
                    at=earlier(at,importer.refresh(season,proof));
                    at=earlier(at,cache.oldest);
                }
                var roster=input.db().queryForMap("""
                    select count(*) registrations,count(distinct team_id) teams from player_season_team where season_id=?
                    """,season);
                if (proof==null) {
                    var game=row.at("/checks/schedule/evidence");
                    roster.put("mode","MATCH");
                    roster.put("matchId",game.path("match_id").asLong());
                    roster.put("requiredTeamIds",List.of(game.path("home_id").asLong(),game.path("away_id").asLong()));
                } else roster.put("requiredTeamIds",new TreeSet<>(input.publisher().activeTeamIds(season)));
                roster.put("registeredTeamIds",input.db().queryForList("""
                    select distinct t.external_id from player_season_team p
                    join team_source t on t.internal_id=p.team_id and t.provider='highlightly'
                    where p.season_id=? order by 1
                    """,Long.class,season));
                gate.pass(row,"roster",at,at.plus(ttl),roster);
                var player=input.db().queryForMap("""
                    select p.external_id player_id,t.external_id team_id,b.appearances,b.goals from player_season_team b
                    join player_source p on p.internal_id=b.player_id and p.provider='highlightly'
                    join team_source t on t.internal_id=b.team_id and t.provider=p.provider
                    where b.season_id=? and b.appearances is not null and b.goals is not null order by p.external_id limit 1
                    """,season);
                gate.pass(row,"player",at,at.plus(ttl),player);
            } catch(Exception e) {
                fail(row,"player",reason(e));
                if (!row.at("/checks/roster/status").asString().equals("PASS")) fail(row,"roster",reason(e));
            }
        }
    }
}
