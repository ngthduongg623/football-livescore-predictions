package vn.football.ingestion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class CoverageTest {
    private final JsonMapper json = new JsonMapper();

    private CoverageRunner.Report run(String failure) {
        var builder = RestClient.builder().baseUrl("https://provider.test");
        var server = MockRestServiceServer.bindTo(builder).build();
        var fixtures = json.readTree(getClass().getResourceAsStream("/provider/coverage.json"));
        server.expect(org.springframework.test.web.client.ExpectedCount.manyTimes(), method(HttpMethod.GET))
            .andRespond(request -> {
                var uri = request.getURI();
                String key = uri.getPath().substring(1);
                String query = uri.getQuery() == null ? "" : uri.getQuery();
                String year = query.contains("season=2025") ? "2025" : "2026";
                String body = fixtures.get(key).toString().replace("\"YEAR\"", year).replace("YEAR-", year + "-");
                if (key.equals("leagues") && failure.equals("gap")) {
                    body = body.replace("2025", "2024").replace("2026-05", "2025-05");
                }
                if (key.equals("fixtures")) body = switch (failure) {
                    case "pen", "missingPen" -> body.replace("\"short\":\"FT\"", "\"short\":\"PEN\"")
                        .replace("\"goals\":", "\"score\":{\"fulltime\":{\"home\":1,\"away\":1},"
                            + (failure.equals("pen") ? "\"penalty\"" : "\"missing\"")
                            + ":{\"home\":3,\"away\":4}},\"goals\":");
                    case "empty" -> "[]";
                    case "scheduled" -> body.replace("\"FT\"", "\"NS\"");
                    case "date" -> body.replace("09-10T", "02-30T");
                    case "undated" -> body.replace("\"date\"", "\"absent\"");
                    case "result" -> body.replace("\"away\":1", "\"away\":null");
                    case "same" -> body.replace("\"id\":2", "\"id\":1");
                    case "noTeam" -> body.replace("\"id\":2", "\"id\":0");
                    case "fallback" -> body.substring(0, body.length()-1).replace("\"id\":10", "\"id\":11")
                        + "," + body.substring(1);
                    default -> body;
                };
                if (key.equals("fixtures/events")) body = switch (failure) {
                    case "events" -> "[]";
                    case "minute" -> body.replace("\"elapsed\":5", "\"elapsed\":-1");
                    case "type" -> "[{}]";
                    case "unknownTeam" -> body.replace("\"id\":2", "\"id\":99");
                    case "missingTeam" -> body.replace("\"team\"", "\"absent\"");
                    case "fallback" -> query.contains("fixture=11") ? body.replace("\"id\":2", "\"id\":99") : body;
                    default -> body;
                };
                if (key.equals("fixtures/statistics")) body = switch (failure) {
                    case "noAway" -> body.replace("\"id\":2", "\"id\":3");
                    case "zero" -> body.replace("\"value\":1", "\"value\":0");
                    case "homeTotal" -> body.replaceFirst("Total Shots", "Other");
                    case "homeTarget" -> body.replaceFirst("Shots on Goal", "Other");
                    case "awayTotal" -> body.replace("\"value\":2", "\"value\":null");
                    case "awayTarget" -> body.replace("Shots on Goal\",\"value\":1", "Shots on Goal\",\"value\":null");
                    default -> body;
                };
                if (key.equals("standings") && failure.startsWith("column-"))
                    body=body.replace(failure.substring(7),"missing");
                if (key.equals("standings") && failure.equals("lastRow"))
                    body=body.replace("\"against\":1","\"missing\":1");
                if (key.equals("players") && failure.equals("name")) body=body.replace("name","missing");
                if (key.equals("players") && failure.equals("games")) body = body.replace("appearences", "absent");
                if (key.equals("players") && failure.equals("goals")) body = body.replace("\"total\":0", "\"total\":null");
                if (query.contains("league=")) {
                    body = body.replace("\"LEAGUE\"", query.split("league=")[1].split("&")[0]);
                }
                if (key.equals("players") && failure.equals("wrong")) body = body.replace(year, "2023");
                if (key.equals("fixtures/statistics") && failure.equals("shots")) body = "[]";
                String errors = failure.equals("body") || failure.equals("blocked") && query.contains("page=4")
                    ? "{\"access\":\"denied\"}" : "[]";
                int total = key.equals("players") ? 4 : 1;
                int page = key.equals("players") ? Integer.parseInt(query.split("page=")[1].split("&")[0]) : 1;
                return withSuccess("{\"errors\":" + errors + ",\"paging\":{\"current\":" + page +
                    ",\"total\":" + total + "},\"response\":" + body + "}",
                    org.springframework.http.MediaType.APPLICATION_JSON).createResponse(request);
            });
        var client = new FootballClient(builder.build(), "test", failure.equals("quota") ? 1 : 200);
        return new CoverageRunner(client, json).check();
    }

    @Test
    void readsPagesInOrderAndStopsAtQuota() {
        var builder = RestClient.builder().baseUrl("https://provider.test");
        var server = MockRestServiceServer.bindTo(builder).build();
        for (int page = 1; page <= 2; page++) {
            server.expect(queryParam("page", String.valueOf(page)))
                .andExpect(header("x-apisports-key", "test"))
                .andRespond(withSuccess("{\"paging\":{\"current\":" + page +
                    ",\"total\":2},\"response\":[]}", org.springframework.http.MediaType.APPLICATION_JSON));
        }
        var client = new FootballClient(builder.build(), "test", 2);
        var pages = new java.util.ArrayList<Integer>();
        client.forEachPage("players", java.util.Map.of(), page -> pages.add(page.at("/paging/current").asInt()));
        assertEquals(java.util.List.of(1,2), pages);
        assertThrows(IllegalStateException.class, () -> client.get("status", java.util.Map.of()));
        server.verify();
    }

    @Test
    void keepsZeroAndTriesAnotherFixture() {
        for (String scenario : new String[]{"zero","fallback"}) {
            var report = run(scenario);
            assertTrue(report.passed(), report.toString());
            for (var row : report.rows()) {
                assertEquals(10, row.get("fixtureId"));
                assertEquals(row.get("season") + "-09-10T18:30:00Z", row.get("fixtureDate"));
                if (scenario.equals("zero")) assertEquals(java.util.Map.of("Total Shots",0,"Shots on Goal",0), row.get("home"));
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
        "gap,NO_PREVIOUS_SEASON", "same,INVALID_TEAMS", "noTeam,INVALID_TEAMS",
        "empty,MISSING_SCHEDULE", "scheduled,MISSING_RESULT", "date,INVALID_FIXTURE_DATE", "undated,MISSING_FIXTURE_DATE",
        "unknownTeam,INVALID_EVENT_TEAM", "missingTeam,INVALID_EVENT_TEAM",
        "result,MISSING_AWAY_GOALS", "events,MISSING_EVENTS", "minute,INVALID_EVENT_MINUTE",
        "type,MISSING_EVENT_TYPE", "noAway,MISSING_AWAY_TOTAL_SHOTS",
        "homeTotal,MISSING_HOME_TOTAL_SHOTS", "homeTarget,MISSING_HOME_SHOTS_ON_GOAL",
        "awayTotal,MISSING_AWAY_TOTAL_SHOTS", "awayTarget,MISSING_AWAY_SHOTS_ON_GOAL",
        "lastRow,MISSING_STANDINGS",
        "column-win,MISSING_STANDINGS", "column-draw,MISSING_STANDINGS", "column-lose,MISSING_STANDINGS",
        "column-for,MISSING_STANDINGS", "column-against,MISSING_STANDINGS", "column-goalsDiff,MISSING_STANDINGS",
        "missingPen,INVALID_FINAL_SCORE", "name,MISSING_PLAYER_NAME",
        "games,MISSING_APPEARANCES", "goals,MISSING_PLAYER_GOALS"
    })
    void explainsFailureForEachPair(String scenario, String reason) {
        var report = run(scenario);
        assertFalse(report.passed());
        assertEquals(10, report.rows().size());
        for (var row : report.rows()) {
            assertEquals(reason, row.get("error"), row.toString());
            if (!scenario.equals("gap")) assertNotNull(row.get("season"));
        }
    }

    @Test
    void listsAllMissingShotFields() {
        var report = run("shots");
        for (var row : report.rows()) {
            assertEquals(java.util.List.of("MISSING_HOME_TOTAL_SHOTS", "MISSING_HOME_SHOTS_ON_GOAL",
                "MISSING_AWAY_TOTAL_SHOTS", "MISSING_AWAY_SHOTS_ON_GOAL"), row.get("issues"));
        }
    }

    @Test
    void separatesPenalties() {
        var report=run("pen");
        assertTrue(report.passed());
        for (var row:report.rows()) {
            assertEquals(1,json.valueToTree(row.get("goals")).path("home").asInt());
            assertEquals(4,json.valueToTree(row.get("penalties")).path("away").asInt());
        }
    }

    @Test
    void validatesEverySeason() {
        var report = run("");
        assertEquals(10, report.rows().size());
        assertTrue(report.passed(), report.toString());
        for (String reason : new String[]{"wrong","shots","blocked","body","quota"}) {
            assertFalse(run(reason).passed(), reason);
        }
    }
}
