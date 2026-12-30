package vn.football.matches;

import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.*;
import vn.football.api.ApiExceptionHandler.Failure;
import static org.junit.jupiter.api.Assertions.*;

class HighlightlyDetailIT extends HighlightlyFixture {
    @Override protected Set<Integer> leagues() { return Set.of(33973,52695,115669); }

    @Test void verifiedDetailsOnly() {
        importer.refresh(config,first);
        long id=id("select id from fixture where external_id=1325438390");
        var repo=new MatchDetailRepository(db,env);
        var service=new MatchDetailImporter.Highlightly(input);
        var fiorentina=matches.get("115669/2026").getFirst();
        long italy=id("select id from fixture where external_id=1319237153");
        var reversed=(ArrayNode)fiorentina.path("statistics");
        reversed.add(reversed.remove(0));
        api.respond("matches/1319237153",json.createArrayNode().add(fiorentina));
        api.respond("statistics/1319237153",json.createArrayNode());
        assertFalse(service.refresh(italy,first));
        var actual=repo.read(italy).data().stats();
        assertEquals(11,actual.home().shotsOnTarget());
        assertEquals(3,actual.away().shotsOnTarget());
        assertNull(actual.home().shots()); // 11+11+5=27, 15+13=28

        var body=(ObjectNode)matches.get("33973/2026").getFirst().deepCopy();
        var events=(ArrayNode)body.path("events");
        ((ObjectNode)events.get(0)).put("time","45+2");
        events.add(((ObjectNode)events.get(0).deepCopy()).put("type","Goal cancelled"));
        var stats=(ArrayNode)body.path("statistics");
        var home=stats.remove(0);
        stats.add(home);
        var values=(ArrayNode)home.path("statistics");
        values.addObject().put("displayName","Possession").put("value",0.56);
        String path="matches/1325438390";
        var payload=json.createArrayNode().add(body);
        api.respond(path,payload);
        api.respond("statistics/1325438390",stats);
        assertFalse(service.refresh(id,first));
        var data=repo.read(id).data();
        assertEquals(2,data.events().size());
        assertEquals(2,data.events().getFirst().addedMinute());
        assertTrue(data.events().getLast().revoked());
        assertEquals(56,data.stats().home().possessionPct());
        assertEquals(4,data.stats().home().shotsOnTarget());
        assertEquals(4,data.stats().away().shotsOnTarget());
        assertNull(data.stats().home().shots());
        events.remove(1);
        for(var side:stats) ((ArrayNode)side.path("statistics")).addObject().put("displayName","Total shots").put("value",14);
        api.responses.remove("statistics/1325438390");
        assertTrue(service.refresh(id,first.plusSeconds(1)));
        assertEquals(14,repo.read(id).data().stats().home().shots());
        assertEquals(1,repo.read(id).data().events().size());
        for(var side:stats) ((ArrayNode)side.path("statistics")).remove(side.path("statistics").size()-1);
        api.responses.put("statistics/1325438390",()->{throw new IllegalStateException("QUOTA");});
        assertEquals("QUOTA",assertThrows(IllegalStateException.class,()->service.refresh(id,first.plusSeconds(2))).getMessage());
        assertEquals(14,repo.read(id).data().stats().home().shots());
        body.put("id",77);
        assertThrows(IllegalStateException.class,()->service.refresh(id,first.plusSeconds(2)));
        assertTrue(repo.read(id).meta().stale());
        body.put("id",1325438390);
        api.responses.put(path,()->{
            db.update("update fixture set home_goals=2 where id=?",id);
            return payload;
        });
        assertThrows(IllegalStateException.class,()->service.refresh(id,first.plusSeconds(3)));
        assertThrows(Failure.class,()->repo.read(id));
    }
}
