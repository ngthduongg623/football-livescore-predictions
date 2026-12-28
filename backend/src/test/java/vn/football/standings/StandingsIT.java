package vn.football.standings;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;
import vn.football.FootballApplication;
import vn.football.api.ApiExceptionHandler;
import vn.football.ingestion.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
class StandingsIT {
    @Container static final PostgreSQLContainer pg = new PostgreSQLContainer("postgres:19.0")
        .withDatabaseName("football_demo");

    @Test void scopeAndOfficialRanks() throws Exception {
        try (var app = new SpringApplicationBuilder(FootballApplication.class).profiles("demo")
                .web(WebApplicationType.NONE).run("--spring.datasource.url="+pg.getJdbcUrl(),
                    "--spring.datasource.username="+pg.getUsername(),"--spring.datasource.password="+pg.getPassword())) {
            var db = app.getBean(JdbcTemplate.class);
            app.getBean(DemoLoader.class).run(null);
            var mvc = MockMvcBuilders.standaloneSetup(app.getBean(StandingsController.class))
                .setControllerAdvice(new ApiExceptionHandler()).build();
            var league = db.queryForObject("select id from league where external_id=1",Long.class);
            var season = db.queryForObject("select id from season where league_id=? and is_current",Long.class,league);
            var stage = db.queryForObject("select id from stage where season_id=? and group_code='A'",Long.class,season);
            var ko = db.queryForObject("select id from stage where season_id=? and not has_table",Long.class,season);
            String path = "/api/v1/leagues/"+league+"/standings?seasonId="+season;
            mvc.perform(get(path)).andExpect(status().isBadRequest());
            mvc.perform(get(path+"&stageId="+stage)).andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.mode").value("DEMO"))
                .andExpect(jsonPath("$.data.publishedAt").isString())
                .andExpect(jsonPath("$.data.confirmedAt").isString())
                .andExpect(jsonPath("$.data.rows",hasSize(4)))
                .andExpect(jsonPath("$.data.rows[0].team.name").value("Hà Nội"))
                .andExpect(jsonPath("$.data.rows[0].goalDifference").value(2))
                .andExpect(jsonPath("$.data.rows[1].goalDifference").value(4))
                .andExpect(jsonPath("$.data.rows[0].points").value(10))
                .andExpect(jsonPath("$.data.rows[1].points").value(10))
                .andExpect(jsonPath("$.data.rows[2].won").value(3))
                .andExpect(jsonPath("$.data.rows[2].points").value(6));
            mvc.perform(get(path+"&stageId="+ko)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasTable").value(false)).andExpect(jsonPath("$.data.rows").isEmpty());
            long other = db.queryForObject("select id from stage where season_id<>? limit 1",Long.class,season);
            mvc.perform(get(path+"&stageId="+other)).andExpect(status().isBadRequest());
            mvc.perform(get("/api/v1/leagues/999999/standings?seasonId="+season)).andExpect(status().isNotFound());
            long wrong = db.queryForObject("select id from league where external_id=2",Long.class);
            mvc.perform(get("/api/v1/leagues/"+wrong+"/standings?seasonId="+season)).andExpect(status().isBadRequest());
            verifyImport(db,app.getBean(ImportPublisher.class));
        }
    }

    private void verifyImport(JdbcTemplate db, ImportPublisher publisher) {
        long league = db.queryForObject("""
            insert into league(provider,external_id,name,country) values('api-football',39,'PL','England') returning id
            """,Long.class);
        long season = db.queryForObject("""
            insert into season(league_id,start_year,starts_on,ends_on,label,is_current)
            values(?,2026,'2026-08-01','2027-05-31','2026',true) returning id
            """,Long.class,league);
        db.update("insert into stage(season_id,name) values(?,'Regular Season')",season);
        db.update("insert into team(provider,external_id,name) values('api-football',11,'One'),('api-football',12,'Two')");
        db.update("insert into participation select ?,id from team where provider='api-football'",season);
        long run=publisher.begin("catalog");
        publisher.stage(run,1,1,"[]");
        publisher.publish(run,null,pages->{});
        var client=mock(FootballClient.class);
        var importer=new StandingsImporter(db,client,publisher);
        var repository=new StandingsRepository(db,new MockEnvironment());
        String row="""
            {"rank":2,"team":{"id":12},"points":-1,"goalsDiff":0,"update":"2026-12-01T00:00:00Z",
             "all":{"played":1,"win":0,"draw":1,"lose":0,"goals":{"for":1,"against":1}}}
            """;
        String second=row.replace("12}","11}").replace("rank\":2","rank\":1").replace("-1,","1,");
        String body="""
            {"response":[{"league":{"id":39,"season":2026,"standings":[[%s]]}}]}
            """;
        var json=new JsonMapper();
        var complete=json.readTree(body.formatted(row+","+second));
        when(client.get("standings",Map.of("league",39,"season",2026))).thenReturn(
            complete,json.readTree(body.formatted(second)),complete);
        assertThrows(ApiExceptionHandler.Failure.class,()->repository.read(league,season,null));
        importer.refresh(true);
        var first=repository.read(league,season,null);
        assertEquals("One",first.data().rows().getFirst().team().name());
        assertEquals(-1,first.data().rows().getLast().points());
        assertThrows(IllegalStateException.class,()->importer.refresh(true));
        var stale=repository.read(league,season,null);
        assertTrue(stale.meta().stale());
        assertEquals(first.data(),stale.data());
        importer.refresh(true);
        assertFalse(repository.read(league,season,null).meta().stale());
        assertEquals(2,repository.read(league,season,null).data().rows().size());
        db.update("update participation set active=false where season_id=? and team_id=(select id from team where external_id=12)",season);
        db.update("insert into team(provider,external_id,name) values('api-football',13,'Three')");
        db.update("insert into participation(season_id,team_id) select ?,id from team where external_id=13",season);
        var confirmed=repository.read(league,season,null).data();
        var outdated=repository.read(league,season,null);
        assertTrue(outdated.meta().stale());
        assertEquals(confirmed.confirmedAt(),outdated.data().confirmedAt());
        assertFalse(outdated.data().rows().getLast().team().active());
        when(client.get(eq("standings"),anyMap())).thenReturn(complete,json.readTree(body.formatted(second)),
            json.readTree(body.formatted(row.replace("12}","13}")+","+second)));
        assertThrows(IllegalStateException.class,()->importer.refresh(true));
        var rejected=repository.read(league,season,null);
        assertTrue(rejected.meta().stale());
        assertEquals(outdated.data(),rejected.data());
        assertThrows(IllegalStateException.class,()->importer.refresh(true));
        assertEquals("Two",repository.read(league,season,null).data().rows().getLast().team().name());
        importer.refresh(true);
        var recovered=repository.read(league,season,null);
        assertFalse(recovered.meta().stale());
        var replacement=recovered.data().rows().getLast().team();
        assertEquals("Three",replacement.name());
        assertTrue(replacement.active());
        db.update("insert into team(provider,external_id,name) values('api-football',14,'Playoff')");
        db.update("insert into participation select ?,id from team where external_id=14",season);
        var games=json.readTree("""
            {"response":[
              {"fixture":{"id":71,"date":"2026-12-01T18:00:00Z","status":{"short":"NS"}},
               "league":{"id":39,"season":2026,"round":"Regular Season - 1"},"teams":{"home":{"id":11},"away":{"id":13}}},
              {"fixture":{"id":72,"date":"2026-12-02T18:00:00Z","status":{"short":"NS"}},
               "league":{"id":39,"season":2026,"round":"Relegation Round"},"teams":{"home":{"id":14},"away":{"id":13}}}]}
            """);
        when(client.get(eq("fixtures"),anyMap())).thenReturn(games);
        new vn.football.matches.FixtureImporter(db,client,publisher).refresh(true);
        long regular=Long.parseLong(recovered.data().stageId());
        long playoff=db.queryForObject("select stage_id from fixture where external_id=72",Long.class);
        assertNotEquals(regular,playoff);
        assertFalse(repository.read(league,season,playoff).data().hasTable());
        importer.refresh(true);
        assertEquals(2,repository.read(league,season,regular).data().rows().size());
        when(client.get(eq("standings"),anyMap())).thenReturn(json.readTree(body.formatted(second)));
        assertThrows(IllegalStateException.class,()->importer.refresh(true));
        assertEquals(13L,db.queryForObject("select external_id from team where id=?",Long.class,Long.parseLong(replacement.id())));
    }
}
