package vn.football.ingestion;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;
import static vn.football.ingestion.ProviderIdentity.Kind.*;

@Testcontainers
class ProviderMigrationIT {
    @Container static final PostgreSQLContainer pg=new PostgreSQLContainer("postgres:19.0");

    @Test void migrateAndRecover() throws Exception {
        var ds=new DriverManagerDataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());
        var db=new JdbcTemplate(ds);
        var manager=new DataSourceTransactionManager(ds);
        Flyway.configure().dataSource(ds).target("11").load().migrate();
        db.execute("""
            insert into sync_cursor values('api-football','PLAYERS');
            insert into league(provider,external_id,name,country) values('api-football',1,'Cup','VN');
            insert into season(league_id,start_year,label,starts_on,ends_on) values(1,2026,'26','2026-01-01','2026-12-31');
            insert into stage(season_id,name) values(1,'League');
            insert into team(provider,external_id,name) values('api-football',1,'A'),('api-football',2,'B');
            insert into participation(season_id,team_id) values(1,1),(1,2);
            insert into fixture(provider,external_id,season_id,stage_id,round,home_id,away_id,status,kickoff_at)
            values('api-football',1,1,1,'1',1,2,'SCHEDULED','2026-01-02 10:00Z');
            insert into user_account(email_key) values('one@example.invalid');
            insert into favorite_fixture(account_id,fixture_id) select id,1 from user_account;
            insert into favorite_team(account_id,team_id) select id,1 from user_account;
            """);
        Flyway.configure().dataSource(ds).load().migrate();
        assertEquals("PLAYERS",db.queryForObject("select next_scope from sync_cursor",String.class));
        assertEquals("api-football",db.queryForObject("select provider from provider_batch",String.class));
        var identity=new ProviderIdentity(db);
        identity.bind(TEAM,"highlightly",1,2,"verified");
        assertEquals(2L,identity.internal(TEAM,"highlightly",1));
        assertEquals(1L,identity.external(TEAM,"api-football",1));
        assertThrows(IllegalStateException.class,()->identity.bind(TEAM,"highlightly",1,1,"conflict"));
        db.update("update fixture set kickoff_at='2026-01-03 10:00Z'");
        var original=Instant.parse("2026-01-02T10:00:00Z");
        assertEquals(1,identity.matchFixture(1,2026,1,"1",1,2,original));
        assertThrows(IllegalStateException.class,()->identity.matchFixture(1,2026,1,"1",2,1,original));
        assertEquals(1,db.queryForObject("select count(*) from favorite_fixture join favorite_team using(account_id)",Integer.class));
        var old=new ImportPublisher(db,manager);
        var publisher=new ImportPublisher(db,manager,"highlightly");
        long run=publisher.begin("details:1");
        assertThrows(IllegalStateException.class,()->old.stage(run,1,1,"{}"));
        db.update("update import_run set lease_until=now()-interval '1 hour' where id=?",run);
        long next=publisher.begin("details:1");
        assertThrows(IllegalStateException.class,()->publisher.stage(run,1,1,"{}"));
        publisher.stage(next,1,1,"{}");
        publisher.publish(next,null,pages->{});
        db.update("update provider_batch set status='SUPERSEDED'");
        new ResourceDatabasePopulator(new ClassPathResource("provider/highlightly/active-batch.sql")).execute(ds);
        db.update("update fixture set round='2', home_id=2,away_id=1");
        assertEquals(0,db.queryForObject("select count(*) from publication where provider='highlightly'",Integer.class));

        var budget=new RequestBudget(db,manager,6);
        try(var pool=Executors.newFixedThreadPool(2)) {
            Callable<Boolean> attempt=()->{
                try {budget.reserve(); return true;}
                catch(IllegalStateException e){assertEquals("QUOTA",e.getMessage());return false;}
            };
            var results=pool.invokeAll(List.of(attempt,attempt));
            assertNotEquals(results.get(0).get(),results.get(1).get());
        }
        assertThrows(IllegalStateException.class,()->new RequestBudget(db,manager,6).reserve());
        db.update("update request_budget set request_times=array[now()-interval '25 hours']");
        budget.reserve();
        budget.observe(5,null);
        var snapshot=new RequestBudget(db,manager,100).snapshot();
        assertEquals(1,snapshot.used24h());
        assertEquals(5,snapshot.remaining());
        assertEquals(0,snapshot.spendable());
        assertNotNull(snapshot.observedAt());
        assertThrows(IllegalStateException.class,()->new RequestBudget(db,manager,100).reserve());
        db.update("update request_budget set observed_at=now()-interval '25 hours'");
        var expired=new RequestBudget(db,manager,100).snapshot();
        assertNull(expired.providerBound());
        assertEquals(94,expired.spendable());
    }

    @Test void blankSchema() {
        var ds=new DriverManagerDataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());
        ds.setSchema("blank");
        Flyway.configure().dataSource(ds).schemas("blank").load().migrate();
        new ResourceDatabasePopulator(new ClassPathResource("provider/highlightly/active-batch.sql")).execute(ds);
        assertEquals("ACTIVE",new JdbcTemplate(ds).queryForObject("select status from provider_batch",String.class));
    }
}
