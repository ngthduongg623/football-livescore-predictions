package vn.football.matches;

import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ObjectNode;
import vn.football.api.ApiExceptionHandler.Failure;
import vn.football.catalog.LeagueController;
import static org.junit.jupiter.api.Assertions.*;

class HighlightlyScheduleIT extends HighlightlyFixture {
    @Test void publishOnlyCompleteSnapshots() {
        var day=LocalDate.parse("2026-12-06");
        assertThrows(Failure.class,()->schedule.read(day,zone,null));
        var broken=config.deepCopy();
        ((ObjectNode)broken.at("/0/years/0")).putNull("endsOn");
        assertEquals("UNVERIFIED_SEASON",assertThrows(IllegalStateException.class,()->importer.refresh(broken,first)).getMessage());
        assertEquals(0,db.queryForObject("select count(*) from publication",Integer.class));
        importer.refresh(config,first);
        var all=schedule.read(day,zone,null);
        assertEquals(1,all.data().size());
        assertEquals("REAL",all.meta().mode());
        assertFalse(all.meta().stale());
        assertTrue(json.valueToTree(all).at("/meta/unconfirmedLeagueIds/0").isString());
        var game=all.data().getFirst();
        long pl=Long.parseLong(game.league().id());
        assertEquals("Tottenham",game.home().name());
        assertEquals("23:30",game.kickoffAt().atZone(zone).toLocalTime().toString());
        assertNull(game.minute());
        assertEquals(1,all.meta().unconfirmedLeagueIds().size());
        assertFalse(all.meta().unconfirmedLeagueIds().contains(game.league().id()));
        var empty=schedule.read(day.plusDays(1),zone,pl);
        assertTrue(empty.data().isEmpty());
        assertTrue(empty.meta().unconfirmedLeagueIds().isEmpty());
        assertFalse(json.valueToTree(empty).path("meta").has("unconfirmedLeagueIds"));
        assertEquals(List.of(game.league().id()),schedule.read(day.plusDays(1),ZoneOffset.UTC,pl).meta().unconfirmedLeagueIds());
        assertFalse(schedule.read(day.plusMonths(2),zone,pl).meta().unconfirmedLeagueIds().isEmpty());
        assertEquals(2,new LeagueController(db,env).leagues().data().size());
        assertEquals(false,db.queryForObject("select has_table from stage where name='Relegation Round'",Boolean.class));
        assertEquals(0,db.queryForObject("""
            select count(*) from stage g join fixture f on f.stage_id=g.id join team t on t.id in(f.home_id,f.away_id)
            where g.has_table and t.name='Saint-Étienne'
            """,Integer.class));

        // A pre-mapped entity may still belong to the original provider.
        db.update("update fixture set provider='api-football',external_id=111 where id=?",Long.valueOf(game.id()));
        db.update("update league set provider='api-football',external_id=39 where id=?",pl);
        var rows=matches.get("33973/2026");
        var row=(ObjectNode)rows.getFirst();
        long activeSeason=id("select season_id from fixture where id="+game.id());
        var oldRound=row.path("round").asString();
        row.put("round","Regular Season - 999");
        assertThrows(IllegalStateException.class,()->importer.refreshSeason(input,activeSeason,first.plusSeconds(1)));
        row.put("round",oldRound);
        var previous=(ObjectNode)matches.get("33973/2025").getFirst();
        long previousId=previous.path("id").asLong();
        long prior=id("select season_id from fixture where external_id="+previousId);
        previous.put("id",1325438390);
        assertThrows(IllegalStateException.class,()->importer.refreshSeason(input,prior,first.plusSeconds(1)));
        previous.put("id",previousId);
        assertEquals(activeSeason,id("select season_id from fixture where id="+game.id()));
        var state=(ObjectNode)row.path("state");
        var score=(ObjectNode)state.path("score");
        state.put("description","Finished after penalties");
        score.put("current","1 - 1").put("penalties","4 - 3");
        importer.refresh(config,first.plusSeconds(1));
        var corrected=schedule.read(day,zone,pl).data().getFirst();
        assertEquals(game.id(),corrected.id());
        assertEquals(4,corrected.penalties().home());
        assertEquals(1,corrected.score().home());
        assertEquals(1L,db.queryForObject("select detail_revision from fixture where id=?",Long.class,Long.valueOf(game.id())));
        score.putNull("current").putNull("penalties");
        state.put("description","Postponed");
        row.putNull("date");
        importer.refresh(config,first.plusSeconds(2));
        assertEquals("POSTPONED",schedule.read(day,zone,pl).data().getFirst().status());
        row.put("date","2026-12-06T17:05:00Z");
        state.put("description","Cancelled");
        importer.refresh(config,first.plusSeconds(3));
        assertTrue(schedule.read(day,zone,pl).data().isEmpty());
        var moved=schedule.read(day.plusDays(1),zone,pl);
        assertEquals(game.id(),moved.data().getFirst().id());
        assertEquals("CANCELLED",moved.data().getFirst().status());
        state.put("description","Not started");
        assertThrows(IllegalStateException.class,()->importer.refresh(config,first));
        rows.add(row); // Same ID returned at offsets 0 and 1.
        assertEquals("INVALID_DATA",assertThrows(IllegalStateException.class,
            ()->importer.refresh(config,first.plusSeconds(4))).getMessage());
        assertEquals("INVALID_DATA",db.queryForObject(
            "select error_code from import_run where scope='catalog' order by id desc limit 1",String.class));
        rows.removeLast();
        // Last season fails during persistence, after previous scopes have been written.
        var regular=matches.get("52695/2025").removeLast();
        assertEquals("MISSING_MAIN_STAGE",assertThrows(IllegalStateException.class,
            ()->importer.refresh(config,first.plusSeconds(5))).getMessage());
        matches.get("52695/2025").add(regular);
        state.put("description","Unknown");
        assertThrows(IllegalStateException.class,()->importer.refresh(config,first.plusSeconds(5)));
        var retained=schedule.read(day.plusDays(1),zone,pl);
        assertTrue(retained.meta().stale());
        assertEquals(moved.meta().confirmedAt(),retained.meta().confirmedAt());
        assertEquals(moved.data(),retained.data());
        db.update("update provider_batch set status='SUPERSEDED'");
        db.update("""
            insert into provider_batch(provider,status,activated_at,coverage_run_id)
            values('highlightly','ACTIVE',now(),gen_random_uuid())
            """);
        assertThrows(Failure.class,()->schedule.read(day,zone,null));
        db.update("update provider_batch set status='SUPERSEDED'");
        assertThrows(Failure.class,()->schedule.read(day,zone,null));
        assertThrows(IllegalStateException.class,()->importer.refresh(config,first.plusSeconds(6)));
    }
}
