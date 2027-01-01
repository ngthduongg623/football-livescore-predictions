package vn.football.notifications;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;
import vn.football.security.WebFixture;

class EventPublicationTest {
 @Test void scoreSequence() {
    try(var pg=new org.testcontainers.postgresql.PostgreSQLContainer("postgres:19.0")){
    pg.start();
    var ds=new org.springframework.jdbc.datasource.DriverManagerDataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());
    org.flywaydb.core.Flyway.configure().dataSource(ds).load().migrate();
    var db=new JdbcTemplate(ds);
    var f=new NotificationFixtures(db);
    db.update("insert into favorite_league(account_id,league_id) values (?,?)",f.a,f.league);
    f.publish(0,()->{});
    f.advance(Duration.ofSeconds(10));
    f.publish(1,()->{}); f.publish(1,()->{});
    assertEquals(1,count(db,f));
    f.advance(Duration.ofSeconds(-1));
    assertThrows(IllegalStateException.class,()->f.publish(0,()->{}));
    db.update("update import_run set status='FAILED' where status='RUNNING'");
    f.advance(Duration.ofSeconds(2));
    f.publish(0,()->{});
    assertEquals("CORRECTION",db.queryForObject("select kind from football_event where fixture_id=? order by received_at desc limit 1",String.class,f.match));
    for(int i=1;i<=18;i++){ f.advance(Duration.ofSeconds(1));f.publish(i,()->{}); }
    assertEquals(20,count(db,f));
    assertEquals(20,db.queryForObject("select count(*) from football_event where received_at-confirmed_at<interval '30 seconds'",Integer.class));
    var diff=new EventDiff(db);
    diff.capture("api-football","fixtures:1",1);
    diff.capture("highlightly","fixtures:1",1);
    diff.capture("demo","details:1",30);
    db.update("""
        insert into match_event(fixture_id,event_key,period,minute,ordinal,kind,team_id)
        values (1,'index:0','FIRST_HALF',10,0,'RED_CARD',1)
        """);
    diff.capture("demo","details:1",31);
    db.update("update match_event set event_key='index:1', ordinal=1");
    diff.capture("demo","details:1",32);
    assertEquals(21,count(db,f));
    db.update("update match_event set revoked=true");
    diff.capture("demo","details:1",33);
    assertEquals(22,count(db,f));
    assertThrows(IllegalStateException.class,()->f.publish(19,()->{throw new IllegalStateException();}));
    assertEquals(22,count(db,f));
    db.update("delete from fixture_baseline where scope='DETAIL'");
    db.update("update fixture set status='SCHEDULED',home_goals=null,away_goals=null where id=1");
    long schedule=db.queryForObject("select schedule_import from fixture where id=1",Long.class);
    diff.capture("demo","fixtures:1",schedule);
    db.update("update fixture set status='FIRST_HALF',home_goals=0,away_goals=0 where id=1");
    diff.capture("demo","fixtures:1",schedule);
    db.update("update match_event set revoked=false");
    diff.capture("demo","details:1",34);
    assertEquals(24,count(db,f));
 }
 }
 int count(JdbcTemplate db,NotificationFixtures f){
    return db.queryForObject("select count(*) from inbox_item where account_id=?",Integer.class,f.a);
 }
}
