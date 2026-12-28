package vn.football.ingestion;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.football.catalog.Competition;
import vn.football.catalog.PlayerImporter;
import vn.football.matches.FixtureImporter;
import vn.football.standings.StandingsImporter;

@Component
@Profile("coverage & !demo")
public class CoverageRunner implements ApplicationRunner {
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
        var file = Path.of("target", "coverage-report.json");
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
                row.put("period", index == 0 ? "current" : "previous");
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
        return new Report(rows.size() == 10 && rows.stream().noneMatch(r -> r.containsKey("error")), rows);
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
        inspectFixtures(client.get("fixtures", params).path("response"), league, year, row);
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

    private void inspectFixtures(JsonNode fixtures, int league, int year, Map<String,Object> row) {
        Set<String> issues = new LinkedHashSet<>();
        boolean scheduled = false;
        for (var match : fixtures) {
            if (!matches(match.path("league"), league, year)) continue;
            scheduled = true;
            if (!Set.of("FT","AET","PEN").contains(match.at("/fixture/status/short").asString(""))) continue;
            int id = count(match.at("/fixture/id"));
            int homeId = count(match.at("/teams/home/id"));
            int awayId = count(match.at("/teams/away/id"));
            Set<String> invalid = new LinkedHashSet<>();
            if (id <= 0) invalid.add("INVALID_FIXTURE_ID");
            if (homeId <= 0 || awayId <= 0 || homeId == awayId) invalid.add("INVALID_TEAMS");
            var date = match.at("/fixture/date");
            Instant kickoff = null;
            if (!date.isString() || date.asString().isBlank()) {
                invalid.add("MISSING_FIXTURE_DATE");
            } else {
                try {
                    kickoff = OffsetDateTime.parse(date.asString()).toInstant();
                } catch (DateTimeParseException e) {
                    invalid.add("INVALID_FIXTURE_DATE");
                }
            }
            if (!"PEN".equals(match.at("/fixture/status/short").asString())) {
                if (count(match.at("/goals/home")) < 0) invalid.add("MISSING_HOME_GOALS");
                if (count(match.at("/goals/away")) < 0) invalid.add("MISSING_AWAY_GOALS");
            }
            FixtureImporter.Result score;
            try {
                score=FixtureImporter.result(match);
            } catch (IllegalStateException invalidScore) {
                issues.addAll(invalid);
                issues.add(invalidScore.getMessage());
                continue;
            }
            if (!invalid.isEmpty()) {
                issues.addAll(invalid);
                continue;
            }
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
            row.put("fixtureDate", kickoff.toString());
            row.put("homeId", homeId);
            row.put("awayId", awayId);
            row.put("goals",Map.of("home",score.home(),"away",score.away()));
            if (score.homePen()!=null) row.put("penalties",Map.of("home",score.homePen(),"away",score.awayPen()));
            row.put("eventCount", events.size());
            row.put("home", home);
            row.put("away", away);
            return;
        }
        if (issues.isEmpty()) issues.add(scheduled ? "MISSING_RESULT" : "MISSING_SCHEDULE");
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
}
