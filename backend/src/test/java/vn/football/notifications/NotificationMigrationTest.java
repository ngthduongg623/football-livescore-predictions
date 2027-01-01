package vn.football.notifications;

import java.time.Duration;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;

class NotificationMigrationTest {
    @Test void upgradeAndRollback() {
        try (var pg = new PostgreSQLContainer("postgres:19.0")) {
            pg.start();
            var ds = new DriverManagerDataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());
            var db = new JdbcTemplate(ds);
            Flyway.configure().dataSource(ds).target("16").load().migrate();
            var f = new NotificationFixtures(db);
            assertNull(db.queryForObject("select to_regclass('favorite_league')::text",String.class));
            Flyway.configure().dataSource(ds).target("22").load().migrate();
            db.update("""
                insert into push_device(device_token_hash,last_cutoff)
                values (decode(repeat('01',32),'hex'),'2026-01-01 07:00:00Z'),
                       (decode(repeat('02',32),'hex'),'2026-01-01 07:00:01Z')
                """);
            Flyway.configure().dataSource(ds).load().migrate();
            assertEquals(java.util.List.of(false,true),db.queryForList(
                "select awaiting_first_digest from push_device order by last_cutoff",Boolean.class));
            db.update("delete from push_device");
            assertEquals(2,db.queryForObject("select count(*) from user_account",Integer.class));
            assertEquals(f.a,db.queryForObject("select account_id from favorite_fixture where fixture_id=?",java.util.UUID.class,f.match));
            assertEquals(f.a,db.queryForObject("select account_id from favorite_team where team_id=?",java.util.UUID.class,f.team));
            String save = "insert into favorite_league(account_id,league_id) values (?,?)";
            db.update(save,f.a,f.league);
            assertThrows(DataIntegrityViolationException.class,()->db.update(save,f.a,f.league));
            assertThrows(DataIntegrityViolationException.class,()->db.update("insert into event_preference(account_id,kind) values (?,'INVALID')",f.a));
            assertEquals(10,EventKind.values().length);
            for (var kind : EventKind.values()) {
                assertFalse(kind.label().isBlank());
                for (var source : EventKind.Source.values()) assertNotNull(kind.coverage(source));
                db.update("insert into event_preference(account_id,kind) values (?,?)",f.a,kind.name());
            }
            db.update("insert into account_inbox(account_id) values (?)",f.a);
            db.update("""
                insert into fixture_baseline(provider,fixture_id,scope,revision,confirmed_at,snapshot)
                values ('demo',?,'SCHEDULE',1,now(),'{}')
                """, f.match);
            String event = """
                insert into football_event(fixture_id,provider,scope,revision,kind,event_key,confirmed_at,context,after_state)
                values (?,'demo','SCHEDULE',1,'SCORE','score-1',now(),
                    '{"home":"X","away":"Y","league":"G","season":2026,"simulated":true}','{"score":"1-0"}')
                """;
            db.update(event,f.match);
            assertThrows(DataIntegrityViolationException.class,()->db.update(event,f.match));
            db.update("insert into inbox_item(account_id,event_id,seq) select ?,id,1 from football_event",f.a);
            assertThrows(DataIntegrityViolationException.class,()->db.update("update inbox_item set expires_at=created_at"));
            assertThrows(DataIntegrityViolationException.class,()->db.update(
                "insert into reminder(fixture_id,kickoff_at,due_at) values (?,now(),now())",f.match));
            db.execute("insert into push_device(device_token_hash) values (decode(repeat('cd',32),'hex'))");
            db.execute("insert into push_challenge(device_id,generation,challenge_hash) select id,0,decode(repeat('ab',32),'hex') from push_device");
            assertThrows(DataIntegrityViolationException.class,()->db.update("update push_challenge set consumed_at=expires_at"));
            assertThrows(DataIntegrityViolationException.class,()->db.update("update push_challenge set generation=1"));
            assertThrows(DataIntegrityViolationException.class,()->db.update("update push_device set enabled=true"));
            assertThrows(DataIntegrityViolationException.class,()->db.update("insert into delivery(device_id,generation) select id,0 from push_device"));
            var daily = "insert into delivery(device_id,generation,digest_date) select id,0,current_date from push_device";
            db.update(daily);
            assertThrows(DataIntegrityViolationException.class,()->db.update(daily));
            var personal = """
                insert into delivery(device_id,generation,event_id,inbox_id)
                select d.id,d.generation,i.event_id,i.id from push_device d cross join inbox_item i
                """;
            db.update(personal);
            assertThrows(DataIntegrityViolationException.class,()->db.update(personal));
            assertThrows(DataIntegrityViolationException.class,()->db.update("update delivery set deadline=due_at"));
            assertThrows(DataIntegrityViolationException.class,()->db.update("update delivery set digest_date=current_date where event_id is not null"));
            f.publish(1,()->{});
            f.advance(Duration.ofSeconds(30));
            assertThrows(IllegalStateException.class,()->f.publish(2,()->{
                db.update(save,f.b,f.league);
                throw new IllegalStateException("rollback");
            }));
            assertEquals(1,db.queryForObject("select home_goals from fixture where id=?",Integer.class,f.match));
            assertEquals(1,db.queryForObject("select count(*) from favorite_league",Integer.class));
        }
    }
}
