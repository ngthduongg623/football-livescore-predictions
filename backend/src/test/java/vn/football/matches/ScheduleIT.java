package vn.football.matches;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import vn.football.FootballApplication;
import vn.football.api.ApiExceptionHandler;
import vn.football.ingestion.FootballClient;
import vn.football.ingestion.ImportPublisher;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.mock.env.MockEnvironment;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
class ScheduleIT {
    @Container static final PostgreSQLContainer pg = new PostgreSQLContainer("postgres:19.0")
        .withDatabaseName("football_demo");
    MockMvc mvc;

    ResultActions day(String date, String zone, String... league) throws Exception {
        var request = get("/api/v1/matches").param("date", date).param("tz", zone);
        if (league.length > 0) request.param("leagueId", league[0]);
        return mvc.perform(request);
    }

    @Test
    void localCalendarAndPublication() throws Exception {
        try (var app = new SpringApplicationBuilder(FootballApplication.class).profiles("demo")
                .web(WebApplicationType.NONE).run("--spring.datasource.url=" + pg.getJdbcUrl(),
                    "--spring.datasource.username=" + pg.getUsername(), "--spring.datasource.password=" + pg.getPassword())) {
            var db = app.getBean(JdbcTemplate.class);
            mvc = MockMvcBuilders.standaloneSetup(app.getBean(ScheduleController.class))
                .setControllerAdvice(new ApiExceptionHandler()).build();
            String tz = "Asia/Ho_Chi_Minh";
            String date = "2026-12-28";
            day(date,tz).andExpect(status().isOk()).andExpect(jsonPath("$.meta.mode").value("DEMO"))
                .andExpect(jsonPath("$.data", hasSize(5)))
                .andExpect(jsonPath("$.data[0].id").isString())
                .andExpect(jsonPath("$.data[0].minute").value(nullValue()))
                .andExpect(jsonPath("$.data[0].score.home").value(1))
                .andExpect(jsonPath("$.data[0].penalties.home").value(4))
                .andExpect(jsonPath("$.data[1].kickoffAt").value("2026-12-28T16:50:00Z"))
                .andExpect(jsonPath("$.data[2].status").value("POSTPONED"))
                .andExpect(jsonPath("$.data[2].kickoffAt").value(nullValue()));
            day(date,tz,"1").andExpect(jsonPath("$.data", hasSize(3)));
            day("2026-12-29","Asia/Tokyo","1").andExpect(jsonPath("$.data[0].kickoffAt").value("2026-12-28T16:50:00Z"));
            day("2026-07-02",tz).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
            day("2025-08-01",tz,"1").andExpect(status().isOk());
            day("2027-05-31",tz,"1").andExpect(status().isOk());
            day("2027-06-01",tz,"1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("DATE_OUT_OF_RANGE"))
                .andExpect(jsonPath("$.error.supportedRanges[0].to").value("2027-05-31"));
            day("2027-06-01",tz).andExpect(status().isOk());
            day("2025-07-31",tz).andExpect(status().isBadRequest());
            day("2026-02-30",tz).andExpect(status().isBadRequest());
            day(date,"invalid").andExpect(status().isBadRequest());
            day(date,tz,"999").andExpect(status().isNotFound());
            day(date,tz,"abc").andExpect(status().isBadRequest());
            for (String[] sample : new String[][] {
                {"2026-03-08","2026-03-09 04:00:00+00"}, {"2026-11-01","2026-11-02 05:00:00+00"}}) {
                db.update("update fixture set kickoff_at=?::timestamptz - interval '1 second' where external_id=1",sample[1]);
                db.update("update fixture set kickoff_at=?::timestamptz where external_id=2",sample[1]);
                day(sample[0],"America/New_York").andExpect(jsonPath("$.data", hasSize(1)));
            }
            db.update("insert into import_run(provider,scope,generation,lease_until,status) values('demo','fixtures',2,now(),'FAILED')");
            day(date,tz).andExpect(jsonPath("$.meta.stale").value(true));
            db.update("delete from publication where scope='fixtures'");
            day(date,tz).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.error.retryable").value(true));
            verifyProviderReschedule(db, app.getBean(ImportPublisher.class));
        }
    }

    private void verifyProviderReschedule(JdbcTemplate db, ImportPublisher publisher) throws Exception {
        db.execute("""
            insert into league(provider,external_id,name,country) values('api-football',39,'Premier League','England');
            insert into season(league_id,start_year,label,starts_on,ends_on,is_current)
                select id,y,y::text,make_date(y,8,1),make_date(y+1,5,31),y=2026
                from league cross join generate_series(2025,2026) y where provider='api-football';
            insert into stage(season_id,name) select s.id,'Regular Season' from season s join league l
                on l.id=s.league_id where l.provider='api-football';
            insert into team(provider,external_id,name) values('api-football',10,'Home'),('api-football',11,'Away');
            insert into participation select s.id,t.id from season s join league l on l.id=s.league_id
                join team t on t.provider=l.provider where l.provider='api-football';
            """);
        long catalog=publisher.begin("catalog");
        publisher.stage(catalog,1,1,"[]");
        publisher.publish(catalog,null,pages->{});
        var source=mock(FootballClient.class);
        var importer=new FixtureImporter(db,source,publisher);
        var repository=new ScheduleRepository(db,new MockEnvironment());
        var date=LocalDate.of(2026,12,28);
        var zone=ZoneId.of("Asia/Ho_Chi_Minh");
        var json=new JsonMapper();
        String fixture="""
            {"response":[{"fixture":{"id":51,"date":"2026-12-28T18:00:00+07:00","status":{"short":"PST"}},
             "league":{"id":39,"season":2026},"teams":{"home":{"id":10},"away":{"id":11}},
             "score":{"fulltime":{"home":1,"away":1},"penalty":{"home":4,"away":3}}}]}
            """;
        var moved=fixture.replace("28T","29T").replace("PST","PEN");
        when(source.get("fixtures",Map.of("league",39,"season",2025))).thenReturn(json.readTree(
            fixture.replace("2026","2025").replace("51","52").replace("PST","TBD")));
        when(source.get("fixtures",Map.of("league",39,"season",2026)))
            .thenReturn(json.readTree(fixture),json.readTree(moved),json.readTree(moved),json.readTree("{\"response\":[]}"));
        importer.refresh(false);
        importer.refresh(true);
        var old=repository.read(date,zone,null).data().getFirst();
        assertEquals("POSTPONED",old.status());
        mvc = MockMvcBuilders.standaloneSetup(new ScheduleController(repository))
            .setControllerAdvice(new ApiExceptionHandler()).build();
        var postponed = day(date.toString(),zone.getId()).andExpect(status().isOk());
        var unknown = day(date.minusYears(1).toString(),zone.getId()).andExpect(status().isOk());
        assertNull(repository.read(date.minusYears(1),zone,null).data().getFirst().kickoffAt());
        importer.refresh(true);
        importer.refresh(true);
        assertTrue(repository.read(date,zone,null).data().isEmpty());
        assertThrows(IllegalStateException.class,()->importer.refresh(true));
        var latest=repository.read(date.plusDays(1),zone,null);
        assertEquals("REAL",latest.meta().mode());
        assertTrue(latest.meta().stale());
        assertEquals(1,latest.data().size());
        var match=latest.data().getFirst();
        assertEquals(old.id(),match.id());
        assertEquals("FINISHED",match.status());
        assertNull(match.minute());
        assertEquals(new ScheduleRepository.Score(1,1),match.score());
        assertEquals(new ScheduleRepository.Score(4,3),match.penalties());
        var corrected=moved.replace("4,","5,");
        var duplicate=moved.replace("}]}", "},"+json.readTree(corrected).at("/response/0")+"]}");
        var params=Map.of("league",39,"season",2026);
        when(source.get("fixtures",params)).thenReturn(json.readTree(duplicate),json.readTree(corrected),json.readTree(moved));
        assertThrows(IllegalStateException.class,()->importer.refresh(true));
        var retained=repository.read(date.plusDays(1),zone,null);
        assertTrue(retained.meta().stale());
        assertEquals(latest.data(),retained.data());
        importer.refresh(true);
        assertEquals(new ScheduleRepository.Score(5,3),repository.read(date.plusDays(1),zone,null).data().getFirst().penalties());
        importer.refresh(true);
        for (String bad:List.of(moved.replace("penalty","missing"),moved.replace("away\":3","away\":4"),
                moved.replace("PEN","FT"))) {
            when(source.get("fixtures",Map.of("league",39,"season",2026))).thenReturn(json.readTree(bad));
            assertThrows(IllegalStateException.class,()->importer.refresh(true));
            assertEquals(match,repository.read(date.plusDays(1),zone,null).data().getFirst());
        }
        day("2026-12-29",zone.getId()).andExpect(jsonPath("$.data[0].penalties.home").value(4))
            .andExpect(jsonPath("$.data[0].score.home").value(1));
        long current=Long.parseLong(match.seasonId());
        var scope="fixtures:"+current;
        var confirmed=db.queryForObject("select confirmed_at from publication where scope=?",java.sql.Timestamp.class,scope);
        db.update("update participation set active=false where season_id=? and team_id=(select id from team where external_id=11)",current);
        db.update("insert into team(provider,external_id,name) values('api-football',12,'Replacement')");
        db.update("insert into participation select ?,id from team where external_id=12",current);
        for (String invalid:List.of(moved,corrected)) {
            when(source.get("fixtures",params)).thenReturn(json.readTree(invalid));
            assertThrows(IllegalStateException.class,()->importer.refresh(true));
            assertEquals(confirmed,db.queryForObject("select confirmed_at from publication where scope=?",java.sql.Timestamp.class,scope));
            var previous=repository.read(date.plusDays(1),zone,null);
            assertTrue(previous.meta().stale());
            assertEquals(match,previous.data().getFirst());
        }
        var valid=moved.replace("11}","12}");
        when(source.get("fixtures",params)).thenReturn(json.readTree(valid));
        importer.refresh(true);
        var recovered=repository.read(date.plusDays(1),zone,null);
        assertFalse(recovered.meta().stale());
        assertEquals("Replacement",recovered.data().getFirst().away().name());
        assertAll(
            ()->postponed.andExpect(jsonPath("$.data[0].penalties").value(nullValue())),
            ()->unknown.andExpect(jsonPath("$.data[0].penalties").value(nullValue())),
            ()->verifyRollover(db,publisher,source,importer,valid,match.league().id()));
    }

    private void verifyRollover(JdbcTemplate db, ImportPublisher publisher, FootballClient source,
                                FixtureImporter importer, String moved, String leagueId) throws Exception {
        var json = new JsonMapper();
        when(source.get("fixtures",Map.of("league",39,"season",2026))).thenReturn(json.readTree(moved));
        importer.refresh(true);
        String confirmed = db.queryForObject("""
            select p.confirmed_at from publication p join season s on p.scope='fixtures:'||s.id
            where s.is_current and p.provider='api-football'
            """, (rs,n)->rs.getTimestamp(1).toInstant().toString());
        long catalog=publisher.begin("catalog");
        publisher.stage(catalog,1,1,"[2027]");
        publisher.publish(catalog,null,pages->db.execute("""
            update season set is_current=false where league_id in (select id from league where provider='api-football');
            insert into season(league_id,start_year,label,starts_on,ends_on,is_current)
                select id,2027,'2027','2027-08-01','2028-05-31',true from league where provider='api-football';
            insert into stage(season_id,name) select id,'Regular Season' from season where start_year=2027;
            insert into participation select s.id,t.id from season s cross join team t
                where s.start_year=2027 and t.provider='api-football';
            """));
        when(source.get("fixtures",Map.of("league",39,"season",2027))).thenReturn(
            json.readTree("{\"response\":[]}"), json.readTree(moved.replace("2026","2027").replace("51","53")));
        assertThrows(IllegalStateException.class,()->importer.refresh(true));
        String tz="Asia/Ho_Chi_Minh";
        for (String[] filter : new String[][]{{},{leagueId}}) {
            day("2027-12-29",tz,filter).andExpect(status().isServiceUnavailable());
            day("2027-08-01",tz,filter).andExpect(status().isServiceUnavailable());
            day("2026-12-29",tz,filter).andExpect(status().isOk()).andExpect(jsonPath("$.meta.stale").value(true))
                .andExpect(jsonPath("$.meta.confirmedAt").value(confirmed))
                .andExpect(jsonPath("$.data[0].score.home").value(1));
            day("2026-12-30",tz,filter).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        }
        importer.refresh(true);
        for (String[] filter : new String[][]{{},{leagueId}}) {
            for (String date : new String[]{"2026-12-29","2027-12-29"}) {
                day(date,tz,filter).andExpect(status().isOk()).andExpect(jsonPath("$.meta.stale").value(false))
                    .andExpect(jsonPath("$.data",hasSize(1)));
            }
            day("2027-08-01",tz,filter).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        }
    }
}
