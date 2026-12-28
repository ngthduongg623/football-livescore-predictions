package vn.football.catalog;

import java.util.*;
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
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
class CatalogIT {
    @Container static final PostgreSQLContainer pg = new PostgreSQLContainer("postgres:19.0")
        .withDatabaseName("football_demo");

    @Test void profiles() throws Exception {
        try (var app = new SpringApplicationBuilder(FootballApplication.class).profiles("demo")
                .web(WebApplicationType.NONE).run("--spring.datasource.url="+pg.getJdbcUrl(),
                    "--spring.datasource.username="+pg.getUsername(),"--spring.datasource.password="+pg.getPassword())) {
            var db = app.getBean(JdbcTemplate.class);
            app.getBean(DemoLoader.class).run(null);
            var mvc = MockMvcBuilders.standaloneSetup(app.getBean(ProfileController.class),app.getBean(SearchController.class))
                .setControllerAdvice(new ApiExceptionHandler()).build();
            String base="/api/v1/";
            mvc.perform(get(base+"search").param("q"," inh QUÂN ").param("size","2").param("page","2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].type").value("PLAYER"));
            for(String q:List.of(" ","x".repeat(101))) mvc.perform(get(base+"search").param("q",q)).andExpect(status().isBadRequest());
            mvc.perform(get(base+"search?q=a&size=51")).andExpect(status().isBadRequest());
            mvc.perform(get(base+"search?q=a&page=0")).andExpect(status().isBadRequest());
            mvc.perform(get(base+"search?q=%25")).andExpect(jsonPath("$.data.total").value(0));
            long team=db.queryForObject("select id from team where external_id=1",Long.class);
            long other=db.queryForObject("select id from team where external_id=2",Long.class);
            long season=db.queryForObject("select season_id from fixture where external_id=1",Long.class);
            long player=db.queryForObject("select id from player where external_id=101",Long.class);
            mvc.perform(get(base+"teams/"+team+"?seasonId="+season)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.upcoming[0].minute").hasJsonPath())
                .andExpect(jsonPath("$.data.upcoming[0].minute").isEmpty())
                .andExpect(jsonPath("$.data.results[0].minute").hasJsonPath())
                .andExpect(jsonPath("$.data.results[0].minute").isEmpty())
                .andExpect(jsonPath("$.data.results.length()").value(6))
                .andExpect(jsonPath("$.data.form.played").value(5))
                .andExpect(jsonPath("$.data.form.won").value(3));
            for (int sample : List.of(3,0)) {
                long target=db.queryForObject("select id from team where external_id=?",Long.class,sample==3?3:201);
                long south=db.queryForObject("select season_id from fixture where external_id=4",Long.class);
                mvc.perform(get(base+"teams/"+target+"?seasonId="+south))
                    .andExpect(jsonPath("$.data.form.played").value(sample));
            }
            String path=base+"players/"+player+"?seasonId="+season+"&teamId=";
            mvc.perform(get(path+team)).andExpect(jsonPath("$.data.goals").value(3))
                .andExpect(jsonPath("$.data.teams.length()").value(2));
            mvc.perform(get(path+other)).andExpect(jsonPath("$.data.goals").value(2));
            mvc.perform(get(path+999999)).andExpect(status().isBadRequest());
            mvc.perform(get(base+"teams/"+team+"?seasonId=999999")).andExpect(status().isBadRequest());
            mvc.perform(get(base+"teams/999999?seasonId="+season)).andExpect(status().isNotFound());
            db.update("delete from publication where provider='demo' and scope='players'");
            mvc.perform(get(base+"teams/"+team+"?seasonId="+season))
                .andExpect(status().isOk()).andExpect(jsonPath("$.meta.stale").value(true))
                .andExpect(jsonPath("$.data.squad").hasJsonPath())
                .andExpect(jsonPath("$.data.squad").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.form.won").value(3))
                .andExpect(jsonPath("$.data.results.length()").value(6))
                .andExpect(jsonPath("$.data.upcoming[0].id").isString());
            db.update("delete from publication where provider='demo' and scope='fixtures'");
            mvc.perform(get(base+"teams/"+team+"?seasonId="+season)).andExpect(status().isServiceUnavailable());
            app.getBean(DemoLoader.class).run(null);
            // A missing result in the newest five must not bring the sixth match into the sample.
            db.update("update fixture set home_goals=null,away_goals=null where provider='demo' and external_id=11");
            mvc.perform(get(base+"teams/"+team+"?seasonId="+season)).andExpect(status().isServiceUnavailable());
            app.getBean(DemoLoader.class).run(null);
            mvc.perform(get(base+"teams/"+team+"?seasonId="+season)).andExpect(jsonPath("$.data.form.won").value(3));
            assertAll(
                ()->assertEquals(0,db.queryForObject("""
                    select count(*) from match_event e join fixture f on f.id=e.fixture_id
                    cross join lateral (values(e.player_id),(e.related_player_id)) persons(id)
                    where f.provider='demo' and persons.id is not null and not exists(
                      select from player_season_team b where b.player_id=persons.id
                      and b.season_id=f.season_id and b.team_id=e.team_id)
                    """,Integer.class)),
                ()->partial(db,app.getBean(ImportPublisher.class)));
        }
    }

    void partial(JdbcTemplate db,ImportPublisher publisher) {
        db.execute("""
            insert into league(provider,external_id,name,country) values('api-football',39,'PL','England');
            insert into season(league_id,start_year,starts_on,ends_on,label,is_current)
              select id,2026,'2026-08-01','2027-05-31','2026',true from league where external_id=39;
            insert into team(provider,external_id,name) values('api-football',11,'One');
            insert into participation select s.id,t.id from season s join league l on s.league_id=l.id
              join team t on t.provider=l.provider where l.external_id=39;
            """);
        var client=mock(FootballClient.class);
        doCallRealMethod().when(client).forEachPage(anyString(),anyMap(),any());
        var json=new JsonMapper();
        String body="""
            {"paging":{"current":1,"total":1},"response":[{"player":{"id":9,"name":"A"},
             "statistics":[{"league":{"id":39,"season":2026},"team":{"id":11},
             "games":{"appearences":4,"position":"Forward"},"goals":{"total":0,"assists":null}}]}]}
            """;
        when(client.get(eq("players"),anyMap())).thenReturn(json.readTree(body),
            json.readTree(body.replace("total\":1","total\":2").replace("total\":0","total\":3")))
            .thenThrow(new IllegalStateException("quota"));
        var importer=new PlayerImporter(db,client,publisher,json);
        importer.refresh(true);
        assertThrows(IllegalStateException.class,()->importer.refresh(true));
        assertEquals(0,db.queryForObject("select goals from player_season_team join player on player.id=player_id where provider='api-football'",Integer.class));
        var sources=new ProfileSources(db,new org.springframework.mock.env.MockEnvironment());
        var search=new SearchRepository(db,sources);
        assertThrows(ApiExceptionHandler.Failure.class,()->search.read("One",1,20));
        long run=publisher.begin("catalog");
        publisher.stage(run,1,1,"[]");
        publisher.publish(run,null,pages->{});
        db.update("""
            insert into season(league_id,start_year,starts_on,ends_on,label,is_current)
            select id,2025,'2025-08-01','2026-05-31','2025',false from league where external_id=39
            """);
        var first=body.replace("total\":1","total\":2").replace("total\":0","total\":3");
        var second=first.replace("current\":1","current\":2").replace("id\":9","id\":8");
        reset(client);
        doCallRealMethod().when(client).forEachPage(anyString(),anyMap(),any());
        when(client.get(eq("players"),anyMap())).thenReturn(json.readTree(first),
            json.readTree(second.replace("\"paging\"","\"results\":2,\"paging\"")),json.readTree(first),json.readTree(second));
        long season=db.queryForObject("select season_id from player_season_team join player on player.id=player_id where provider='api-football'",Long.class);
        assertAll(
            ()->assertEquals(1,search.read("One",1,20).data().total()),
            ()->assertThrows(IllegalStateException.class,()->importer.refresh(true)),
            ()->assertTrue(sources.meta(List.of(season),false).stale()),
            ()->assertEquals(0,db.queryForObject("select goals from player_season_team join player on player.id=player_id where external_id=9",Integer.class)));
        importer.refresh(true);
        assertFalse(sources.meta(List.of(season),false).stale());
        var found=search.read("A",1,20);
        assertEquals(2,found.data().total());
        assertTrue(found.meta().stale());
        assertEquals(List.of("PL 2025"),found.data().missingPlayerSeasons());
        long fixtures=publisher.begin("fixtures:"+season);
        publisher.stage(fixtures,1,1,"[]");
        publisher.publish(fixtures,null,pages->{});
        var profiles=new ProfileRepository(db,sources);
        long team=db.queryForObject("select id from team where external_id=11",Long.class);
        var before=profiles.team(team,season);
        assertEquals(2,before.data().squad().size());
        when(client.get(eq("players"),anyMap())).thenReturn(json.readTree(first),
            json.readTree(second.replace("\"paging\"","\"results\":2,\"paging\"")),json.readTree(first),json.readTree(second));
        assertThrows(IllegalStateException.class,()->importer.refresh(true));
        var after=profiles.team(team,season);
        assertEquals(before.data(),after.data());
        assertTrue(after.meta().stale());
        importer.refresh(true);
        assertFalse(profiles.team(team,season).meta().stale());
        db.update("delete from publication where provider='api-football' and scope=?","players:"+season);
        assertEquals(1,search.read("One",1,20).data().total());
        var partial=profiles.team(team,season);
        assertTrue(partial.meta().stale());
        assertNull(partial.data().squad());
        assertEquals(before.data().form(),partial.data().form());
        when(client.get(eq("players"),anyMap())).thenReturn(json.readTree(first),json.readTree(second));
        importer.refresh(true);
        assertEquals(before.data(),profiles.team(team,season).data());
        assertFalse(profiles.team(team,season).meta().stale());
        db.update("update participation set active=false where season_id=?",season);
        assertEquals(0,search.read("One",1,20).data().total());
        assertEquals(0,search.read("A",1,20).data().total());
    }
}
