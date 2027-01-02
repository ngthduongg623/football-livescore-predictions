package vn.football.catalog;

import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.*;
import vn.football.matches.HighlightlyFixture;
import static org.junit.jupiter.api.Assertions.*;

class MatchRosterIT extends HighlightlyFixture {
    @Test void matchSheetPreservesUnknownsAndRejectsWrongIds() {
        importer.refresh(config,first);
        long team=id("select id from team where external_id=40781");
        long season=id("select season_id from fixture where external_id=1325438390");
        var profiles=new ProfileRepository(db,new ProfileSources(db,env));
        var service=new PlayerImporter.Highlightly(input,new HighlightlyRoster(input));
        var sheet=json.readTree("""
            {"homeTeam":{"id":40781,"initialLineup":[[{"id":11,"name":"Alex","position":"Keeper"},{"id":14,"name":"Sam"}]],
             "substitutes":[{"id":12,"name":"Ben","position":"Forward"}],"coach":{"id":45,"name":"Coach"}},
             "awayTeam":{"id":36526,"initialLineup":[[{"id":13,"name":"Chris"}]]}}
            """);
        api.respond("lineups/1325438390",sheet);
        api.respond("players/11",json.readTree("[{\"id\":11,\"fullName\":\"Alex\"}]"));
        api.respond("players/11/statistics",json.readTree("""
            [{"id":11,"perCompetition":[{"type":"national league","season":"26/27","league":"Premier League",
              "club":"Tottenham Hotspur","gamesPlayed":2,"goals":0}]}]
            """));
        api.respond("players/14",json.readTree("[{\"id\":14,\"fullName\":\"Sam\"}]"));
        var second=(ArrayNode)api.responses.get("players/11/statistics").get().deepCopy();
        ((ObjectNode)second.get(0)).put("id",14);
        ((ObjectNode)second.at("/0/perCompetition/0")).put("gamesPlayed",7).put("goals",3);
        api.respond("players/14/statistics",second);
        service.refreshMatch(season);
        var alex=profiles.player(id("select id from player where external_id=11"),season,team).data();
        assertEquals("Keeper",alex.position());
        assertEquals(2,alex.appearances());
        assertEquals(0,alex.goals());
        var sam=profiles.player(id("select id from player where external_id=14"),season,team).data();
        assertEquals(7,sam.appearances());
        assertEquals(3,sam.goals());
        var data=profiles.team(team,season).data();
        assertTrue(data.squadPartial());
        assertEquals(3,data.squad().size());
        long sub=id("select id from player where external_id=12");
        assertEquals("Forward",profiles.player(sub,season,team).data().position());
        assertNull(profiles.player(sub,season,team).data().appearances());
        ((ObjectNode)sheet.at("/awayTeam/initialLineup/0/0")).put("id",11);
        assertEquals("DUPLICATE_PLAYER",assertThrows(IllegalStateException.class,()->service.refreshMatch(season)).getMessage());
        ((ObjectNode)sheet.path("awayTeam")).put("id",111);
        assertEquals("WRONG_LINEUP_TEAM",assertThrows(IllegalStateException.class,()->service.refreshMatch(season)).getMessage());
        assertEquals(data.squad(),profiles.team(team,season).data().squad());
    }
}
