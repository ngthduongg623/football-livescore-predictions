package vn.football.catalog;

import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.*;
import vn.football.matches.HighlightlyFixture;
import static org.junit.jupiter.api.Assertions.*;

class HighlightlyPlayerIT extends HighlightlyFixture {
    private final java.time.Instant observed=java.time.Instant.now().minusSeconds(1);
    private ObjectNode registration(long team,String club,long player) {
        var entry=json.createObjectNode().put("teamId",team).put("league","Premier League").put("club",club)
            .put("aliasEvidence","verified club link").put("noticeCount",1);
        entry.putArray("notices").addObject().put("index",0).put("url","https://example.org/official/"+team)
            .put("effective","2026-08-01").put("fetchedAt",observed.toString()).putArray("players")
            .addObject().put("sourceId","reg-"+player).put("id",player).put("evidence","verified link");
        return entry;
    }

    @Test void registrationAndRestart() throws Exception {
        importer.refresh(config,first);
        long team=id("select id from team where external_id=40781");
        long away=id("select id from team where external_id=36526");
        long season=id("select season_id from fixture where external_id=1325438390");
        var sources=new ProfileSources(db,env);
        var profiles=new ProfileRepository(db,sources);
        var search=new SearchRepository(db,sources);
        var roster=new HighlightlyRoster(input);
        var service=new PlayerImporter.Highlightly(input,roster);
        api.add("players",Map.of("name","Alex"),List.of(json.createObjectNode().put("id",11)));
        api.respond("lineups/1325438390",json.readTree("[{\"players\":[{\"playerId\":12}]}]"));
        assertEquals(Set.of(11L,12L),roster.candidates("Alex",List.of(1325438390L)));
        api.respond("lineups/1325438390",json.readTree("""
            {"homeTeam":{"id":40781,"initialLineup":[[{"id":11}],[{"id":12}]],
             "substitutes":[{"id":13}],"coach":{"id":45}},"awayTeam":{"id":36526}}
            """));
        assertEquals(Set.of(11L,12L,13L),roster.candidates(null,List.of(1325438390L)));
        var club=new HighlightlyRoster.Club("Premier League","Manchester City");
        var registered=new HighlightlyRoster.Registration(1,club,"fixture",Set.of(177254L));
        var sample=new HighlightlyRoster.Plan(first,Map.of(1L,registered),new TreeSet<>(Set.of(177254L)));
        var real=resource("provider/highlightly/player.json").at("/0/perCompetition");
        var previous=service.statistics(2025,sample,177254,real).get(1L);
        var current=service.statistics(2026,sample,177254,real).get(1L);
        assertEquals(35,previous.appearances());
        assertEquals(27,previous.goals());
        assertEquals(16,current.appearances());
        assertEquals(15,current.goals());
        var proof=json.createObjectNode().put("leagueId",33973).put("year",2026).put("through",observed.toString());
        var teams=proof.putArray("teams");
        var a=registration(40781,"Spurs",11);
        var b=registration(36526,"Arsenal",11);
        teams.add(a).add(b);
        var notice=(ObjectNode)b.at("/notices/0");
        notice.put("fetchedAt",java.time.Instant.now().plusSeconds(3600).toString());
        assertThrows(IllegalStateException.class,()->roster.verify(input.season(season,false),proof));
        notice.put("fetchedAt",observed.toString());
        b.put("noticeCount",2);
        assertThrows(IllegalStateException.class,()->service.refresh(season,proof));
        var supplement=((ArrayNode)b.path("notices")).addObject().put("index",1).put("url","https://example.org/updates")
            .put("effective","2026-10-02").put("fetchedAt",observed.toString()).putArray("players").addObject()
            .put("sourceId","reg-12").put("evidence","verified link");
        assertThrows(IllegalStateException.class,()->service.refresh(season,proof));
        supplement.put("id",12);
        b.put("club","Spurs");
        assertThrows(IllegalStateException.class,()->service.refresh(season,proof));
        b.put("club","Arsenal");
        for(int id:List.of(11,12)) {
            var profile=json.createObjectNode().put("id",id).put("fullName","Alex "+id);
            profile.putObject("profile").putObject("position").put("main","Forward");
            api.respond("players/"+id,json.createArrayNode().add(profile));
        }
        var stats=json.createObjectNode().put("id",11);
        var lines=stats.putArray("perCompetition");
        var row=(ObjectNode)resource("provider/highlightly/player.json").at("/0/perCompetition/0");
        row.put("club","Spurs").put("goals",0).putNull("assists");
        lines.add(row).add(row.deepCopy().put("club","Arsenal").put("goals",2));
        api.respond("players/11/statistics",json.createArrayNode().add(stats));
        api.responses.put("players/12/statistics",()->{ throw new IllegalStateException("QUOTA"); });
        assertEquals("QUOTA",assertThrows(IllegalStateException.class,()->service.refresh(season,proof)).getMessage());
        var missing=profiles.team(team,season);
        assertNull(missing.data().squad());
        assertTrue(missing.meta().stale());
        assertEquals(1,missing.data().form().played());
        assertEquals(1,missing.data().results().size());
        assertEquals(0,search.read("alex",1,10).data().total());
        assertEquals("12",db.queryForObject("select work_id from sync_cursor where provider='highlightly'",String.class));
        var saved=api.responses.remove("players/11/statistics");
        api.responses.remove("players/12"); // The profile was saved before the quota interruption.
        var unused=json.createObjectNode().put("id",12);
        unused.putArray("perCompetition");
        api.respond("players/12/statistics",json.createArrayNode().add(unused));
        db.update("update roster_checkpoint set fetched_at=now()-interval '1 day' where season_id=?",season);
        var oldest=db.queryForObject("select min(fetched_at) from roster_checkpoint",java.sql.Timestamp.class);
        assertEquals(oldest.toInstant(),service.refresh(season,proof));
        assertFalse(profiles.team(away,season).data().squadPartial());
        assertEquals("FULL_ROSTER_AVAILABLE",assertThrows(IllegalStateException.class,()->service.refreshMatch(season)).getMessage());
        assertEquals(2,profiles.team(away,season).data().squad().size());
        assertEquals(3,search.read("aLeX",1,10).data().total());
        long id=id("select id from player where external_id=11");
        var home=profiles.player(id,season,team).data();
        assertEquals(2,home.teams().size());
        assertEquals(0,home.goals());
        assertNull(home.assists());
        assertEquals(2,profiles.player(id,season,away).data().goals());
        assertEquals(1,id("select count(*) from roster_evidence"));
        assertEquals(0,id("select count(*) from roster_checkpoint"));
        api.responses.put("players/11/statistics",saved);
        lines.add(row);
        assertEquals("AMBIGUOUS_STATISTICS",assertThrows(IllegalStateException.class,
            ()->service.refresh(season,proof)).getMessage());
        assertTrue(profiles.player(id,season,away).meta().stale());
        assertEquals(2,profiles.player(id,season,away).data().goals());
        db.update("update import_run set batch_id=null where scope=?", "players:"+season);
        assertEquals(0,search.read("Alex",1,10).data().total());
        assertNull(profiles.team(team,season).data().squad());
        assertEquals(1,profiles.team(team,season).data().results().size());
    }
}
