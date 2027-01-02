package vn.football.ingestion;

import java.time.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class ProviderSwitchIT {
    @Container static final PostgreSQLContainer pg=new PostgreSQLContainer("postgres:19.0");

    @Test void copySwitchAndRestore(@org.junit.jupiter.api.io.TempDir java.nio.file.Path root) throws Exception {
        try(var ds=new com.zaxxer.hikari.HikariDataSource()) {
            ds.setJdbcUrl(pg.getJdbcUrl());
            ds.setUsername(pg.getUsername());
            ds.setPassword(pg.getPassword());
            exercise(ds,root);
        }
    }

    private void exercise(javax.sql.DataSource ds,java.nio.file.Path root) throws Exception {
        var db=new JdbcTemplate(ds);
        Flyway.configure().dataSource(ds).target("11").load().migrate();
        db.execute("""
            insert into league(provider,external_id,name,country) values('api-football',39,'Premier League','England');
            insert into season(league_id,start_year,label,starts_on,ends_on,is_current)
                values(1,2026,'26','2026-08-01','2027-05-31',true);
            insert into stage(season_id,name) values(1,'Regular Season');
            insert into team(provider,external_id,name) values('api-football',1,'A'),('api-football',2,'B'),('api-football',3,'Retired');
            insert into participation(season_id,team_id) values(1,1),(1,2),(1,3);
            insert into fixture(provider,external_id,season_id,stage_id,round,home_id,away_id,status,kickoff_at)
                values('api-football',1,1,1,'Regular Season - 1',1,2,'SCHEDULED','2026-12-06 10:00Z');
            insert into user_account(email_key) values('one@example.invalid'),('two@example.invalid');
            insert into favorite_fixture(account_id,fixture_id) select id,1 from user_account where email_key like 'one%';
            insert into favorite_team(account_id,team_id) select id,1 from user_account where email_key like 'one%';
            insert into favorite_team(account_id,team_id) select id,3 from user_account where email_key like 'two%';
            """);
        Flyway.configure().dataSource(ds).load().migrate();
        var json=new JsonMapper();
        var manager=new DataSourceTransactionManager(ds);
        var service=new ProviderSwitch(db,manager,json);
        var budget=new RequestBudget(db,manager,100);
        var config=new CoverageGate(json).config;
        var api=new CoverageFeed(root,config);
        var settings=new org.springframework.mock.env.MockEnvironment().withProperty("HIGHLIGHTLY_API_KEY","offline")
            .withProperty("football.report-dir",root.toString());
        var runner=new CoverageRunner.Highlightly(db,settings,api,budget,manager,json);
        var gate=(CoverageGate)org.springframework.test.util.ReflectionTestUtils.getField(runner,"gate");
        ((tools.jackson.databind.node.ArrayNode)gate.config).removeAll().addAll((tools.jackson.databind.node.ArrayNode)config);
        var file=root.resolve("coverage-report.json").toFile();
        var registration=root.resolve("registrations/33973-2026.json");
        var proof=java.nio.file.Files.readString(registration);
        java.nio.file.Files.writeString(registration,"{}");
        settings.setProperty("football.coverage.run-id",UUID.randomUUID().toString());
        assertThrows(IllegalStateException.class,()->runner.run(null));
        var absent=json.readTree(file);
        assertEquals(0,absent.at("/quota/usedTodayVN").asInt(-1));
        assertEquals(95,absent.at("/quota/spendable").asInt(-1));
        assertFalse(absent.path("quota").hasNonNull("providerBound"));
        assertEquals(10,absent.path("rows").size());
        assertEquals("INVALID_ID",absent.at("/rows/0/checks/roster/error").asString());
        assertEquals("NOT_CHECKED",absent.at("/rows/1/checks/schedule/status").asString());
        assertEquals(0,api.requests);
        settings.setProperty("football.coverage.resume",absent.path("batchId").asString());
        java.nio.file.Files.writeString(registration,proof);
        settings.setProperty("football.coverage.run-id",UUID.randomUUID().toString());
        assertThrows(IllegalStateException.class,()->runner.run(null));
        var failed=json.readTree(file);
        assertEquals(10,failed.path("rows").size());
        assertEquals("QUOTA",failed.at("/rows/0/error").asString());
        assertEquals(0,db.queryForObject("select count(*) from publication",Integer.class));
        UUID batch=UUID.fromString(failed.path("batchId").asString());
        settings.setProperty("football.coverage.resume",batch.toString());
        int count=api.requests;
        db.update("update team set name='Changed' where id=1");
        settings.setProperty("football.coverage.run-id",UUID.randomUUID().toString());
        assertThrows(IllegalStateException.class,()->runner.run(null));
        assertEquals("BASE_CHANGED",json.readTree(file).path("error").asString());
        assertEquals(count,api.requests);
        db.update("update team set name='A' where id=1");
        api.interrupt=false;
        UUID run=UUID.randomUUID();
        settings.setProperty("football.coverage.run-id",run.toString());
        runner.run(null);
        var report=json.readTree(file);
        gate.validate(report,run,Instant.now());
        var sample=report.path("rows").valueStream().filter(r->r.at("/checks/roster/evidence/mode").isString())
            .findFirst().orElseThrow();
        assertEquals("MATCH",sample.at("/checks/roster/evidence/mode").asString());
        assertEquals(4,sample.at("/checks/roster/evidence/registrations").asInt());
        assertTrue(sample.at("/checks/details/evidence/home_shots").isNull());
        var wrong=sample.deepCopy();
        ((tools.jackson.databind.node.ObjectNode)wrong.at("/checks/roster/evidence")).put("matchId",1);
        assertThrows(IllegalStateException.class,()->CoverageGate.validateEvidence(wrong,"roster",wrong.at("/checks/roster/evidence")));
        assertEquals(0,db.queryForObject("select count(*) from publication",Integer.class));
        try(var stage=service.open(batch)) {
            FootballSource source=new HighlightlySnapshot(stage.db(),batch,json);
            var season=new FootballSource.Season(33973,2026);
            assertEquals("highlightly",source.provider());
            var first=source.schedule(season).getFirst();
            var tx=new org.springframework.transaction.support.TransactionTemplate(stage.manager());
            for(String damage:List.of(
                    "delete from match_event",
                    "update import_run set batch_id=null where scope like 'players:%'",
                    "delete from table_row",
                    "delete from player_season_team")) {
                tx.executeWithoutResult(status->{
                    stage.db().update(damage);
                    assertThrows(RuntimeException.class,()->new HighlightlySnapshot(stage.db(),batch,json).verify(report.at("/rows/0")),damage);
                    status.setRollbackOnly();
                });
            }
            assertEquals(20,source.standings(season).getFirst().rows().size());
            assertEquals(1,source.profiles(season,first.home().id()).size());
            assertEquals(2,source.detail(report.at("/rows/0/checks/details/evidence/matchId").asLong()).statistics().size());
        }
        var invalid=UUID.randomUUID();
        var forged=(tools.jackson.databind.node.ObjectNode)report.deepCopy();
        forged.put("runId",invalid.toString());
        ((tools.jackson.databind.node.ObjectNode)forged.at("/rows/0/checks/details/evidence")).put("matchId",1);
        service.record(invalid,batch,forged);
        assertThrows(IllegalStateException.class,()->service.activate(invalid));
        assertThrows(RuntimeException.class,()->service.activate(UUID.randomUUID()));
        assertEquals(0,db.queryForObject("select count(*) from publication",Integer.class));
        var stale=UUID.randomUUID();
        var expired=(tools.jackson.databind.node.ObjectNode)report.deepCopy();
        expired.put("runId",stale.toString());
        ((tools.jackson.databind.node.ObjectNode)expired.at("/rows/0/checks/player")).put("expiresAt",Instant.now().minusSeconds(1).toString());
        assertThrows(IllegalStateException.class,()->service.record(stale,batch,expired));
        db.execute("""
            create function fault() returns trigger language plpgsql as $$
            begin if new.status='ACTIVE' then raise exception 'test'; end if; return new; end $$;
            create trigger injected before update on provider_batch for each row execute function fault();
            """);
        assertThrows(RuntimeException.class,()->service.activate(run));
        assertEquals("A",db.queryForObject("select name from team where id=1",String.class));
        assertEquals(0,db.queryForObject("select count(*) from publication",Integer.class));
        db.execute("drop trigger injected on provider_batch");
        var retry=UUID.randomUUID();
        service.record(retry,batch,((tools.jackson.databind.node.ObjectNode)report).put("runId",retry.toString()));
        service.activate(retry);
        assertEquals("Mapped",db.queryForObject("select name from team where id=1",String.class));
        var one=db.queryForObject("select id from user_account where email_key like 'one%'",UUID.class);
        var two=db.queryForObject("select id from user_account where email_key like 'two%'",UUID.class);
        var env=new org.springframework.mock.env.MockEnvironment();
        env.setActiveProfiles("real");
        var schedule=new vn.football.matches.ScheduleRepository(db,env);
        assertEquals(1,schedule.read(LocalDate.parse("2026-12-06"),ZoneOffset.UTC,null,one).data().size());
        assertEquals(0,schedule.read(LocalDate.parse("2026-12-06"),ZoneOffset.UTC,null,two).data().size());
        var selections=new vn.football.favorites.SelectionRepository(db,env);
        assertEquals(false,selections.teams(two,null).getFirst().get("available"));
        assertEquals(true,selections.matches(one,null).getFirst().get("available"));
        assertEquals(0,db.queryForObject("select count(*) from request_budget",Integer.class));
        long newTeam=db.queryForObject("select id from team where external_id=3397303",Long.class);
        long newFixture=db.queryForObject("select id from fixture where season_id=1 and home_id=?",Long.class,newTeam);
        db.update("insert into favorite_team(account_id,team_id) values(?,?)",two,newTeam);
        db.update("insert into favorite_fixture(account_id,fixture_id) values(?,?)",two,newFixture);
        service.rollback(batch);
        assertEquals("A",db.queryForObject("select name from team where id=1",String.class));
        assertEquals("api-football",db.queryForObject("select provider from provider_batch where status='ACTIVE'",String.class));
        assertEquals(0,db.queryForObject("select count(*) from publication",Integer.class));
        assertEquals(2,selections.teams(two,null).size());
        assertEquals(false,selections.teams(two,null).getLast().get("available"));
        assertEquals(1,selections.matches(one,null).size());
        assertThrows(RuntimeException.class,()->service.activate(retry));
        settings.setProperty("football.coverage.resume","");
        var again=UUID.randomUUID();
        settings.setProperty("football.coverage.run-id",again.toString());
        runner.run(null);
        var next=service.activate(again);
        assertEquals(newTeam,db.queryForObject("select id from team where external_id=3397303",Long.class));
        assertEquals(newFixture,db.queryForObject("select fixture_id from favorite_fixture where account_id=?",Long.class,two));
        var publisher=new ImportPublisher(db,manager,"highlightly");
        var ids=new ProviderIdentity(db);
        var input=new HighlightlyImport(db,publisher,ids,api,json);
        var schedules=new HighlightlySchedule(db,publisher,ids,api,json);
        var tables=new vn.football.standings.StandingsImporter.Highlightly(input);
        var players=new vn.football.catalog.PlayerImporter.Highlightly(input,new vn.football.catalog.HighlightlyRoster(input));
        var details=new vn.football.matches.MatchDetailImporter.Highlightly(input);
        var allowance=org.mockito.Mockito.mock(RequestBudget.class);
        var sync=new SyncScheduler.Real(input,allowance,schedules,details,tables,players,root.toString());
        sync.enable(next);
        var now=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).plusSeconds(30);
        db.update("""
            insert into sync_due(batch_id,work,checked_at)
            select ?,work,? from (select 'catalog' work union all
                select case when is_current then 'current:' else 'previous:' end||id from season) t
            """,next,java.sql.Timestamp.from(now));
        count=api.requests;
        schedule.read(LocalDate.parse("2026-12-06"),ZoneOffset.UTC,null,one);
        selections.matches(one,null);
        assertEquals(count,api.requests);
        org.mockito.Mockito.when(allowance.remaining()).thenReturn(5);
        sync.run(Clock.fixed(now,ZoneOffset.UTC));
        assertEquals(count,api.requests);
        assertTrue(db.queryForObject("select next_scope from sync_cursor where provider='highlightly'",String.class).startsWith("players:"));
        var restarted=new SyncScheduler.Real(input,allowance,schedules,details,tables,players,root.toString());
        restarted.enable(next);
        org.mockito.Mockito.when(allowance.remaining()).thenReturn(8,6,5);
        restarted.run(Clock.fixed(now,ZoneOffset.UTC));
        assertEquals(1,db.queryForObject("select count(*) from sync_due where work like 'players:%'",Integer.class));
        assertEquals(1,db.queryForObject("select count(*) from sync_due where work like 'detail:%'",Integer.class));
        assertEquals(41,api.requests-count);
        verifyCadence(db,input,next,root,now);
        service.rollback(next);
        api.omitStats=true;
        settings.setProperty("football.coverage.run-id",UUID.randomUUID().toString());
        assertThrows(IllegalStateException.class,()->runner.run(null));
        var incomplete=json.readTree(file);
        assertEquals("INCOMPLETE_DETAIL",incomplete.at("/rows/0/checks/details/error").asString());
        assertEquals(2,incomplete.at("/rows/0/checks/details/attempts/0/missing").size());
        assertTrue(incomplete.at("/rows/0/checks/details/attempts/0/matchId").asLong()>0);
        assertEquals(0,db.queryForObject("select count(*) from publication",Integer.class));
    }

    private void verifyCadence(JdbcTemplate db,HighlightlyImport input,UUID batch,java.nio.file.Path root,Instant now) throws Exception {
        var schedules=org.mockito.Mockito.mock(HighlightlySchedule.class);
        var tables=org.mockito.Mockito.mock(vn.football.standings.StandingsImporter.Highlightly.class);
        var details=org.mockito.Mockito.mock(vn.football.matches.MatchDetailImporter.Highlightly.class);
        var players=org.mockito.Mockito.mock(vn.football.catalog.PlayerImporter.Highlightly.class);
        var allowance=org.mockito.Mockito.mock(RequestBudget.class);
        org.mockito.Mockito.when(allowance.remaining()).thenReturn(100);
        var scheduler=new SyncScheduler.Real(input,allowance,schedules,details,tables,players,root.toString());
        scheduler.enable(batch);
        db.update("delete from sync_cursor where provider='highlightly'");
        long fixture=db.queryForObject("select min(fixture_id) from match_stats",Long.class);
        db.update("update match_stats set shots_on_target=null where fixture_id=?",fixture);
        db.update("insert into sync_due(batch_id,work,checked_at) values(?,?,?)",batch,"missing:"+fixture,java.sql.Timestamp.from(now));
        scheduler.run(Clock.fixed(now.plusSeconds(21599),ZoneOffset.UTC));
        org.mockito.Mockito.verify(details,org.mockito.Mockito.never()).refresh(org.mockito.ArgumentMatchers.eq(fixture),org.mockito.ArgumentMatchers.any());
        scheduler.run(Clock.fixed(now.plusSeconds(21600),ZoneOffset.UTC));
        org.mockito.Mockito.verify(details).refresh(fixture,now.plusSeconds(21600));
        scheduler.run(Clock.fixed(now.plus(Duration.ofDays(1)),ZoneOffset.UTC));
        org.mockito.Mockito.verify(schedules,org.mockito.Mockito.times(5)).refreshSeason(
            org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyLong(),org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.verify(schedules,org.mockito.Mockito.never()).refresh(org.mockito.ArgumentMatchers.any(Instant.class));
        var week=now.plus(Duration.ofDays(7));
        scheduler.run(Clock.fixed(week,ZoneOffset.UTC));
        org.mockito.Mockito.verify(schedules).refresh(week);
        org.mockito.Mockito.verify(tables,org.mockito.Mockito.times(10)).refresh(
            org.mockito.ArgumentMatchers.anyLong(),org.mockito.ArgumentMatchers.eq(week));
        assertTrue(db.queryForObject("select count(*) from sync_due where batch_id=? and work like 'players:%'",Integer.class,batch)>=3);
    }
}
