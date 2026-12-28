package vn.football.ingestion;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;
import vn.football.FootballApplication;
import vn.football.catalog.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class RecoveryIT {
    @Container static final PostgreSQLContainer pg = new PostgreSQLContainer("postgres:19.0")
        .withDatabaseName("football_demo");
    private static final String KEY = "test-" + UUID.randomUUID();

    private SpringApplicationBuilder demo() {
        return new SpringApplicationBuilder(FootballApplication.class).web(WebApplicationType.NONE)
            .profiles("demo");
    }

    private static String page(int index,int goals) {
        return """
            {"paging":{"current":%d,"total":2},"results":1,"response":[
              {"player":{"id":%d,"name":"Player"},"statistics":[{"league":{"id":39,"season":2026},
               "team":{"id":1},"games":{"appearences":8},"goals":{"total":%d}}]}]}
            """.formatted(index,index,goals);
    }

    @Test void interruptedImportAndRestart(CapturedOutput output) {
        String[] args={"--spring.datasource.url="+pg.getJdbcUrl(),"--spring.datasource.username="+pg.getUsername(),
            "--spring.datasource.password="+pg.getPassword()};
        int samples;
        try (var app=demo().run(args)) {
            var db=app.getBean(JdbcTemplate.class);
            var publisher=app.getBean(ImportPublisher.class);
            samples=db.queryForObject("select count(*) from fixture where provider='demo'",Integer.class);
            assertTrue(samples>0);
            db.execute("""
                insert into league(provider,external_id,name,country) values('api-football',39,'Test','England');
                insert into season(league_id,start_year,starts_on,ends_on,label,is_current)
                  select id,2026,'2026-08-01','2027-05-31','2026',true from league where provider='api-football';
                insert into team(provider,external_id,name) values('api-football',1,'Test');
                insert into participation(season_id,team_id) select s.id,t.id from season s join league l
                  on l.id=s.league_id join team t on t.provider=l.provider where l.provider='api-football';
                """);
            var builder=RestClient.builder().baseUrl("https://provider.test");
            var http=MockRestServiceServer.bindTo(builder).build();
            var client=new FootballClient(builder.build(),KEY,10);
            var importer=new PlayerImporter(db,client,publisher,new JsonMapper());
            http.expect(queryParam("page","1")).andRespond(withSuccess(page(1,0),MediaType.APPLICATION_JSON));
            http.expect(queryParam("page","2")).andRespond(withSuccess(page(2,0),MediaType.APPLICATION_JSON));
            http.expect(queryParam("page","1")).andRespond(withSuccess(page(1,3),MediaType.APPLICATION_JSON));
            http.expect(times(4),queryParam("page","2")).andRespond(withException(new IOException(KEY)));
            http.expect(queryParam("page","1")).andRespond(withSuccess(page(1,3),MediaType.APPLICATION_JSON));
            http.expect(queryParam("page","2")).andRespond(withSuccess(page(2,2),MediaType.APPLICATION_JSON));
            importer.refresh(true);
            var scope=db.queryForObject("select scope from publication where provider='api-football'",String.class);
            long old=db.queryForObject("select import_id from publication where scope=?",Long.class,scope);
            var job=new SyncScheduler.Job(SyncScheduler.Scope.PLAYERS,()->importer.refresh(true));
            new SyncScheduler(client,List.of(job),true).runDue(Instant.EPOCH);
            assertEquals(old,db.queryForObject("select import_id from publication where scope=?",Long.class,scope));
            assertEquals(1,db.queryForObject("select count(*) from import_run where status='FAILED' and scope=? and page_cursor=1",Integer.class,scope));
            String goals="select goals from player_season_team join player on player.id=player_id where provider='api-football' order by external_id";
            assertEquals(List.of(0,0),db.queryForList(goals,Integer.class));
            long abandoned=publisher.begin(scope);
            publisher.stage(abandoned,1,2,"[]");
            db.update("update import_run set lease_until=now()-interval '1 minute' where id=?",abandoned);
            importer.refresh(true);
            http.verify();
            assertEquals(List.of(3,2),db.queryForList(goals,Integer.class));
            assertEquals("EXPIRED",db.queryForObject("select error_code from import_run where id=?",String.class,abandoned));
            assertThrows(IllegalStateException.class,()->publisher.publish(abandoned,null,pages->fail()));
            assertEquals(1,client.remaining());
            assertEquals(2,app.getBean(LeagueController.class).leagues().data().size());
            long catalog=publisher.begin("catalog");
            publisher.stage(catalog,1,1,"[]");
            publisher.publish(catalog,null,pages->{});
            var real=new LeagueController(db,new org.springframework.mock.env.MockEnvironment()).leagues();
            assertEquals(1,real.data().size());
            assertEquals("REAL",real.meta().mode());
        }
        try (var app=demo().run(args)) {
            var db=app.getBean(JdbcTemplate.class);
            assertEquals(samples,db.queryForObject("select count(*) from fixture where provider='demo'",Integer.class));
            assertEquals(2,db.queryForObject("select count(*) from player_season_team join player on player.id=player_id where provider='api-football'",Integer.class));
            assertEquals(0,db.queryForObject("""
                select count(*) from player_season_team b join player p on p.id=b.player_id
                join team t on t.id=b.team_id where t.provider<>p.provider
                """,Integer.class));
        }
        assertFalse(output.getAll().contains(KEY));
    }

    @Test void deniedQuotaAndPlan(CapturedOutput output) {
        for (var status:List.of(HttpStatus.UNAUTHORIZED,HttpStatus.FORBIDDEN,HttpStatus.TOO_MANY_REQUESTS)) {
            var builder=RestClient.builder().baseUrl("https://provider.test");
            var http=MockRestServiceServer.bindTo(builder).build();
            http.expect(header("x-apisports-key",KEY)).andRespond(withStatus(status).body(KEY));
            var client=new FootballClient(builder.build(),KEY,5);
            var error=assertThrows(IllegalStateException.class,()->client.get("players",Map.of()));
            assertEquals(status.value()==429?"QUOTA":"ACCESS_DENIED",error.getMessage());
            assertEquals(0,client.remaining());
            assertEquals("QUOTA",assertThrows(IllegalStateException.class,()->client.get("players",Map.of())).getMessage());
            http.verify();
        }
        var builder=RestClient.builder().baseUrl("https://provider.test");
        var http=MockRestServiceServer.bindTo(builder).build();
        http.expect(header("x-apisports-key",KEY)).andRespond(withSuccess(
            "{\"response\":[],\"errors\":{\"plan\":\""+KEY+"\"}}",MediaType.APPLICATION_JSON));
        var client=new FootballClient(builder.build(),KEY,1);
        assertEquals("PLAN_RESTRICTION",assertThrows(IllegalStateException.class,()->client.get("standings",Map.of())).getMessage());
        assertFalse(output.getAll().contains(KEY));
        http.verify();
    }
}
