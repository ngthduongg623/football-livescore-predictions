package vn.football.matches;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;
import vn.football.FootballApplication;
import vn.football.api.ApiExceptionHandler;
import vn.football.ingestion.*;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
class MatchDetailIT {
    @Container static final PostgreSQLContainer pg = new PostgreSQLContainer("postgres:19.0")
        .withDatabaseName("football_demo");

    @Test void detailAndImport() throws Exception {
        try (var app = new SpringApplicationBuilder(FootballApplication.class).profiles("demo")
                .web(WebApplicationType.NONE).run("--spring.datasource.url=" + pg.getJdbcUrl(),
                    "--spring.datasource.username=" + pg.getUsername(), "--spring.datasource.password=" + pg.getPassword())) {
            var db = app.getBean(JdbcTemplate.class);
            app.getBean(DemoLoader.class).run(null);
            var mvc = MockMvcBuilders.standaloneSetup(app.getBean(MatchDetailController.class))
                .setControllerAdvice(new ApiExceptionHandler()).build();
            String path = "/api/v1/matches/{id}";
            long id = db.queryForObject("select id from fixture where external_id=1",Long.class);
            mvc.perform(get(path,id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.mode").value("DEMO"))
                .andExpect(jsonPath("$.data.id").value(String.valueOf(id)))
                .andExpect(jsonPath("$.data.minute").value(nullValue()))
                .andExpect(jsonPath("$.data.score.home").value(1))
                .andExpect(jsonPath("$.data.penalties.home").value(4))
                .andExpect(jsonPath("$.data.events",hasSize(5)))
                .andExpect(jsonPath("$.data.events[0].minute").value(45))
                .andExpect(jsonPath("$.data.events[0].addedMinute").value(2))
                .andExpect(jsonPath("$.data.events[1].minute").value(50))
                .andExpect(jsonPath("$.data.events[1].kind").value("SUBSTITUTION"))
                .andExpect(jsonPath("$.data.events[1].relatedPlayer.name").isString())
                .andExpect(jsonPath("$.data.events[2].minute").value(50))
                .andExpect(jsonPath("$.data.events[2].relatedPlayer").value(nullValue()))
                .andExpect(jsonPath("$.data.events[3].revoked").value(true))
                .andExpect(jsonPath("$.data.stats.home.shotsOnTarget").value(6))
                .andExpect(jsonPath("$.data.stats.away.shotsOnTarget").value(3))
                .andExpect(jsonPath("$.data.stats.away.redCards").value(0))
                .andExpect(jsonPath("$.data.stats.home.possessionPct").value(nullValue()));
            mvc.perform(get(path,db.queryForObject("select id from fixture where external_id=2",Long.class)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.events").isEmpty())
                .andExpect(jsonPath("$.data.stats.home.shots").value(nullValue()));
            mvc.perform(get(path,999999)).andExpect(status().isNotFound());
            mvc.perform(get(path,"sim-1")).andExpect(status().isBadRequest());
            verifyImport(db,app.getBean(ImportPublisher.class),app.getBean(JsonMapper.class));
        }
    }

    private void verifyImport(JdbcTemplate db, ImportPublisher publisher, JsonMapper json) throws Exception {
        db.execute("""
            insert into league(provider,external_id,name,country) values('api-football',39,'Premier League','England');
            insert into season(league_id,start_year,label,starts_on,ends_on,is_current)
              select id,2026,'2026','2026-08-01','2027-05-31',true from league where provider='api-football';
            insert into stage(season_id,name) select s.id,'Regular Season' from season s join league l
              on s.league_id=l.id where l.provider='api-football';
            insert into team(provider,external_id,name) values('api-football',10,'Home'),('api-football',11,'Away');
            insert into participation select s.id,t.id from season s join league l on l.id=s.league_id
              join team t on l.provider=t.provider where t.provider='api-football';
            insert into fixture(provider,external_id,season_id,stage_id,home_id,away_id,kickoff_at,status,home_goals,away_goals)
              select h.provider,51,g.season_id,g.id,h.id,a.id,now(),'FINISHED',1,0 from stage g
              cross join team h cross join team a where h.external_id=10 and a.external_id=11 and g.group_code='ALL';
            """);
        var source = mock(FootballClient.class);
        var repository = new MatchDetailRepository(db, new org.springframework.mock.env.MockEnvironment());
        var api = MockMvcBuilders.standaloneSetup(new MatchDetailController(repository))
            .setControllerAdvice(new ApiExceptionHandler()).build();
        long id = db.queryForObject("select id from fixture where external_id=51",Long.class);
        long season = db.queryForObject("select season_id from fixture where id=?",Long.class,id);
        String path = "/api/v1/matches/"+id;
        long prior=db.queryForObject("""
            insert into season(league_id,start_year,label,starts_on,ends_on,is_current)
            select league_id,2025,'2025','2025-08-01','2026-05-31',false from season where id=? returning id
            """,Long.class,season);
        for (var scope : new String[]{"catalog","fixtures:"+season,"fixtures:"+prior}) {
            long run = publisher.begin(scope);
            publisher.stage(run,1,1,"[]");
            publisher.publish(run,null,pages->{});
        }
        api.perform(get(path)).andExpect(status().isServiceUnavailable());
        when(source.remaining()).thenReturn(100);
        var importer = new MatchDetailImporter(db,source,publisher);
        var params = Map.of("fixture",51L);
        String events = """
            {"response":[
             {"time":{"elapsed":50},"type":"Card","detail":"Yellow Card","team":{"id":11}},
             {"time":{"elapsed":45,"extra":2},"type":"Goal","team":{"id":10},"player":{"id":8,"name":"A"}},
             {"time":{"elapsed":60},"type":"Var","detail":"Goal cancelled","team":{"id":11}}]}
            """;
        String stats = """
            {"response":[{"team":{"id":10},"statistics":[{"type":"Ball Possession","value":"51%"},
              {"type":"Shots on Goal","value":0},{"type":"Total Shots","value":2}]}]}
            """;
        when(source.get("fixtures/events",params)).thenReturn(json.readTree(events));
        when(source.get("fixtures/statistics",params)).thenReturn(json.readTree(stats));
        importer.refresh();
        importer.refresh();
        verify(source,times(1)).get("fixtures/events",params);
        api.perform(get(path)).andExpect(status().isOk())
            .andExpect(jsonPath("$.meta.mode").value("REAL"))
            .andExpect(jsonPath("$.meta.stale").value(false))
            .andExpect(jsonPath("$.data.events[0].player.name").value("A"))
            .andExpect(jsonPath("$.data.events[2].revoked").value(true))
            .andExpect(jsonPath("$.data.stats.home.shotsOnTarget").value(0))
            .andExpect(jsonPath("$.data.stats.away.shotsOnTarget").value(nullValue()));
        assertEquals(3,db.queryForObject("select count(*) from match_event where fixture_id=(select id from fixture where external_id=51)",Integer.class));
        assertEquals(51,db.queryForObject("select possession_pct from match_stats where fixture_id=(select id from fixture where external_id=51)",Integer.class));
        db.update("update publication set confirmed_at=now()-interval '7 hours' where provider='api-football'");
        when(source.get("fixtures/events",params)).thenReturn(json.readTree(events.replace("Yellow Card","Red Card")));
        importer.refresh();
        assertEquals(1,db.queryForObject("select count(*) from match_event where kind='RED_CARD'",Integer.class));
        db.update("update publication set confirmed_at=now()-interval '25 hours' where provider='api-football'");
        when(source.get("fixtures/events",params)).thenReturn(json.readTree(events));
        when(source.get("fixtures/statistics",params)).thenReturn(json.readTree(stats.replace("10","99")));
        assertThrows(IllegalStateException.class,importer::refresh);
        var last = repository.read(id).meta().confirmedAt();
        api.perform(get(path)).andExpect(status().isOk())
            .andExpect(jsonPath("$.meta.stale").value(true))
            .andExpect(jsonPath("$.meta.confirmedAt").value(last.toString()))
            .andExpect(jsonPath("$.data.events[1].kind").value("RED_CARD"));
        when(source.get("fixtures/statistics",params)).thenReturn(json.readTree(stats));
        importer.refresh();
        api.perform(get(path)).andExpect(jsonPath("$.meta.stale").value(false))
            .andExpect(jsonPath("$.data.events[1].kind").value("YELLOW_CARD"));
        // The old event response is already in flight when the fixture score changes.
        db.update("update publication set confirmed_at=now()-interval '25 hours' where scope=?","details:"+id);
        String correction="""
            {"response":[{"fixture":{"id":51,"date":"2026-12-28T18:00:00Z","status":{"short":"FT"}},
             "league":{"id":39,"season":2026},"teams":{"home":{"id":10},"away":{"id":11}},
             "goals":{"home":0,"away":0}}]}
            """;
        when(source.get("fixtures",Map.of("league",39,"season",2026))).thenReturn(json.readTree(correction));
        when(source.get("fixtures/statistics",params)).thenAnswer(call->{
            new FixtureImporter(db,source,publisher).refresh(true);
            return json.readTree(stats);
        }).thenThrow(new IllegalStateException("SOURCE_UNAVAILABLE")).thenReturn(json.readTree(stats));
        assertEquals("FIXTURE_CHANGED",assertThrows(IllegalStateException.class,importer::refresh).getMessage());
        var schedule=new ScheduleRepository(db,new org.springframework.mock.env.MockEnvironment());
        var listed=schedule.read(java.time.LocalDate.of(2026,12,28),java.time.ZoneOffset.UTC,null).data().getFirst();
        assertEquals(String.valueOf(id),listed.id());
        assertEquals(new ScheduleRepository.Score(0,0),listed.score());
        api.perform(get(path)).andExpect(status().isServiceUnavailable());
        assertThrows(IllegalStateException.class,importer::refresh);
        api.perform(get(path)).andExpect(status().isServiceUnavailable());
        when(source.get("fixtures/events",params)).thenReturn(json.readTree(events.replace(
            "\"type\":\"Goal\"","\"type\":\"Var\",\"detail\":\"Goal cancelled\"")));
        importer.refresh();
        api.perform(get(path)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.score.home").value(0))
            .andExpect(jsonPath("$.data.score.away").value(0))
            .andExpect(jsonPath("$.data.events[0].revoked").value(true))
            .andExpect(jsonPath("$.meta.stale").value(false));
        assertEquals(listed,repository.read(id).data().match());
        db.update("insert into team(provider,external_id,name) values('api-football',12,'Replacement')");
        db.update("insert into participation select ?,id from team where external_id=12",season);
        db.update("update fixture set away_id=(select id from team where external_id=12) where id=?",id);
        api.perform(get(path)).andExpect(status().isServiceUnavailable());
        assertEquals(0,db.queryForObject("select count(*) from match_event where fixture_id=?",Integer.class,id));
        assertEquals(0,db.queryForObject("select count(*) from match_stats where fixture_id=?",Integer.class,id));
        assertThrows(IllegalStateException.class,importer::refresh);
        api.perform(get(path)).andExpect(status().isServiceUnavailable());
        when(source.get("fixtures/events",params)).thenReturn(json.readTree(events.replace("11","12")));
        importer.refresh();
        api.perform(get(path)).andExpect(jsonPath("$.data.away.name").value("Replacement"));
    }
}
