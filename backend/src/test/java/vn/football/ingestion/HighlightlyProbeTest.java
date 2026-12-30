package vn.football.ingestion;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HighlightlyProbeTest {
    private final JsonMapper json=new JsonMapper();
    private final HighlightlyClient client=mock(HighlightlyClient.class);
    @TempDir Path dir;

    @Test void discoveryChecksThirdResultAndKeepsRosterUnverified() throws Exception {
        var match=json.readTree("""
            {"id":3,"league":{"id":33973,"season":2026},"state":{"description":"Finished","score":{"current":"0 - 0"}},
            "homeTeam":{"id":10},"awayTeam":{"id":20},"events":[{"team":{"id":10},"playerId":100}],"statistics":[]}
            """);
        var page=json.createObjectNode();
        page.putObject("pagination").put("offset",200);
        page.putArray("data").add(match.deepCopy()).add(match.deepCopy()).add(match);
        when(client.get(eq("matches"),anyMap())).thenReturn(page).thenThrow(new IllegalStateException("QUOTA"));
        when(client.get("matches/3",Map.of())).thenReturn(json.createArrayNode().add(match));
        when(client.get("statistics/3",Map.of())).thenReturn(json.createArrayNode());
        when(client.get("lineups/3",Map.of())).thenReturn(json.readTree("""
            {"homeTeam":{"id":10,"initialLineup":[[{"id":100}]]},"awayTeam":{"id":20,"substitutes":[{"id":200}]}}
            """));
        when(client.get("players/100",Map.of())).thenReturn(json.readTree("[{\"id\":100,\"fullName\":\"Test\"}]"));
        new HighlightlyProbe(client,json,dir.toString()).run(
            new org.springframework.boot.DefaultApplicationArguments("--discovery"));
        var row=json.readTree(dir.resolve("probe-report.json").toFile()).at("/rows/0");
        assertEquals(200,row.at("/lineupCandidates/20/0").asInt());
        assertTrue(row.path("profileVerified").asBoolean());
        assertEquals("NOT_CHECKED",row.path("roster").asString());
        assertFalse(Files.exists(dir.resolve("coverage-report.json")));
    }

    @Test void interruptedBatchDoesNotLoseRowsOrWriteCoverage() throws Exception {
        when(client.get(anyString(),anyMap())).thenThrow(new IllegalStateException("QUOTA"));
        new HighlightlyProbe(client,json,dir.toString()).run(null);
        var report=json.readTree(dir.resolve("probe-report.json").toFile());
        assertEquals(10,report.path("rows").size());
        for(var row:report.path("rows")) {
            assertEquals("NOT_CHECKED",row.path("shots").asString());
            assertEquals("QUOTA",row.path("reason").asString());
        }
        assertFalse(report.has("passed"));
        assertFalse(Files.exists(dir.resolve("coverage-report.json")));
        verify(client,times(1)).get(anyString(),anyMap());
    }

    @Test void noInferredTotalEvenWhenSubtotalsAgree() throws Exception {
        var file=getClass().getResourceAsStream("/provider/highlightly/matches.json");
        for(var match:json.readTree(file)) {
            var result=HighlightlyProbe.shots(match.path("statistics"),match);
            assertEquals(2,result.size());
            for(var team:result) {
                assertNull(team.total());
                assertNotNull(team.onTarget());
            }
        }
    }

    @Test void directZeroBelongsToTheCorrectTeam() {
        var teams=json.readTree("""
            {"homeTeam":{"id":1},"awayTeam":{"id":2}}
            """);
        var stats=json.readTree("""
            [{"team":{"id":2},"statistics":[{"displayName":"Total shots","value":5},{"displayName":"Shots on target","value":3}]},
             {"team":{"id":1},"statistics":[{"displayName":"Total shots","value":0},{"displayName":"Shots on target","value":0}]}]
            """);
        var result=HighlightlyProbe.shots(stats,teams);
        assertEquals(0,result.getFirst().total());
        assertEquals(3,result.getLast().onTarget());
    }
}
