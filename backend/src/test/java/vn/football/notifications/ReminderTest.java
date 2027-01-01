package vn.football.notifications;
import org.junit.jupiter.api.Test;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.football.security.WebFixture;
import static org.junit.jupiter.api.Assertions.*;

class ReminderTest extends WebFixture {
 @Test void reschedule() throws Exception {
    var db=app.getBean(JdbcTemplate.class);
    db.update("insert into user_account(email_key) values('reminder@example.test')");
    db.update("insert into favorite_fixture select id,2,now() from user_account where email_key='reminder@example.test'");
    var job=new ReminderScheduler(db,Clock.systemUTC());
    var start=Instant.parse("2026-12-28T12:00:00Z");
    db.update("update fixture set kickoff_at=? where id=2",java.sql.Timestamp.from(start.plusSeconds(3600)));
    job.run(start);
    db.update("update fixture set kickoff_at=kickoff_at+interval '1 hour' where id=2");
    job.run(start.plusSeconds(1800));
    job.run(start.plusSeconds(2700));
    assertEquals(0,db.queryForObject("select count(*) from inbox_item",Integer.class));
    var due=start.plusSeconds(6300);
    try(var pool=java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
        var first=pool.submit(()->job.run(due));
        var second=pool.submit(()->new ReminderScheduler(db,Clock.systemUTC()).run(due));
        first.get(); second.get();
    }
    var at=due;
    for(String status:java.util.List.of("POSTPONED","CANCELLED","SCHEDULED")){
        at=at.plusSeconds(3600);
        db.update("update fixture set status='SCHEDULED',kickoff_at=? where id=2",java.sql.Timestamp.from(at.plusSeconds(900)));
        job.run(at.minusSeconds(5));
        db.update("update fixture set status=? where id=2",status);
        if(status.equals("SCHEDULED"))db.update("delete from favorite_fixture");
        job.run(at);
    }
    new ReminderScheduler(db,Clock.systemUTC()).run(at.plusSeconds(5));
    assertEquals(1,db.queryForObject("select count(*) from inbox_item",Integer.class));
 }
}
