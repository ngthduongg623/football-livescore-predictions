package vn.football.standings;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ObjectNode;
import vn.football.matches.HighlightlyFixture;
import static org.junit.jupiter.api.Assertions.*;

class HighlightlyStandingsIT extends HighlightlyFixture {
    private void expand(int league,int size) {
        var games=matches.get(league+"/2026");
        for(int i=2;i<size;i+=2) {
            var match=(ObjectNode)games.getFirst().deepCopy();
            match.put("id",league*100+i);
            ((ObjectNode)match.path("homeTeam")).put("id",league*100+i).put("name","Team "+i);
            ((ObjectNode)match.path("awayTeam")).put("id",league*100+i+1).put("name","Team "+(i+1));
            games.add(match);
        }
    }

    private void fullTable(int external,int size) throws Exception {
        var games=matches.get(external+"/2026");
        var data=json.createObjectNode();
        data.set("league",games.getFirst().path("league"));
        var rows=data.putArray("groups").addObject().put("name",data.at("/league/name").asString()+" ").putArray("standings");
        var sample=resource("provider/highlightly/standings.json");
        for (var game:games) for (var side:java.util.List.of("homeTeam","awayTeam")) {
            var row=(ObjectNode)sample.deepCopy();
            row.put("position",rows.size()+1);
            row.set("team",game.path(side));
            rows.add(row);
        }
        api.respond("standings",data);
        long league=id("select id from league where external_id="+external);
        long season=id("select id from season where league_id="+league+" and is_current");
        new StandingsImporter.Highlightly(input).refresh(season,first);
        var result=new StandingsRepository(db,env).read(league,season,null).data().rows();
        assertEquals(size,result.size());
        assertEquals(size,result.getLast().rank());
    }

    @Test void publishOnlyCompleteGroups() throws Exception {
        expand(33973,20);
        expand(52695,18);
        importer.refresh(config,first);
        fullTable(33973,20);
        fullTable(52695,18);
        long league=id("select id from league where external_id=52695");
        long season=id("select id from season where league_id="+league+" and start_year=2025");
        long stage=id("select id from stage where has_table and season_id="+season);
        var service=new StandingsImporter.Highlightly(input);
        var repo=new StandingsRepository(db,env);
        var root=json.createObjectNode();
        root.putObject("league").put("id",52695).put("season",2025).put("name","Ligue 1");
        var groups=root.putArray("groups");
        var group=groups.addObject().put("name","Ligue 1");
        var rows=group.putArray("standings");
        var a=(ObjectNode)resource("provider/highlightly/standings.json");
        ((ObjectNode)a.path("team")).put("id",72268);
        ((ObjectNode)a.path("total")).put("scoredGoals",41).put("receivedGoals",11);
        a.put("points",17);
        var b=a.deepCopy().put("position",2).put("points",18);
        ((ObjectNode)b.path("team")).put("id",9900);
        ((ObjectNode)b.path("total")).put("scoredGoals",11).put("receivedGoals",41);
        rows.add(a).add(b);
        api.respond("standings",root);
        service.refresh(season,first);
        var table=repo.read(league,season,stage).data();
        assertEquals(17,table.rows().getFirst().points());
        assertEquals(30,table.rows().getFirst().goalDifference());
        assertEquals(-30,table.rows().getLast().goalDifference());
        rows.remove(1);
        assertThrows(IllegalStateException.class,()->service.refresh(season,first.plusSeconds(1)));
        rows.add(b);
        for(long invalid:new long[]{72268,905397}) {
            ((ObjectNode)b.path("team")).put("id",invalid);
            assertThrows(IllegalStateException.class,()->service.refresh(season,first.plusSeconds(2)));
        }
        ((ObjectNode)b.path("team")).put("id",9900);
        assertThrows(IllegalStateException.class,()->service.refresh(season,first.minusSeconds(1)));
        var retained=repo.read(league,season,stage);
        assertTrue(retained.meta().stale());
        assertEquals(table,retained.data());
        ((ObjectNode)b.path("total")).putNull("receivedGoals");
        service.refresh(season,first.plusSeconds(3));
        assertNull(repo.read(league,season,stage).data().rows().getLast().goalDifference());
        db.update("update stage set group_code='A' where id=?",stage);
        db.update("insert into stage(season_id,name,group_code,has_table) values(?,'Regular Season','B',true)",season);
        group.put("name","A");
        groups.addObject().put("name","B").putArray("standings").add(a);
        a.put("points",20);
        assertThrows(IllegalStateException.class,()->service.refresh(season,first.plusSeconds(4)));
        assertEquals(17,repo.read(league,season,stage).data().rows().getFirst().points());
    }
}
