package vn.football.notifications;

import java.time.*;
import jakarta.servlet.http.Cookie;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.football.security.*;
import static org.junit.jupiter.api.Assertions.*;

class NotificationRegressionTest extends WebFixture {
    JdbcTemplate db;
    UUID owner;
    final String secret=DeviceService.token();
    SessionRepository.Session session;
    DeliveryRepository repo;
    InboxWriter writer;

    @BeforeEach void setup(){
        db=app.getBean(JdbcTemplate.class);
        repo=app.getBean(DeliveryRepository.class);
        writer=new InboxWriter(db);
        owner=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values(?,'test',now()) returning id",UUID.class,UUID.randomUUID()+"@example.test");
        session=app.getBean(SessionRepository.class).issue(owner,Instant.now());
        db.update("insert into favorite_league(account_id,league_id) values(?,1)",owner);
        db.update("""
            insert into push_device(device_token_hash,endpoint,p256dh,auth,enabled,sid)
            values(?,'https://example.invalid/a',?,?,true,?)
            """,DeviceService.hash(secret),new byte[65],new byte[16],session.sid());
    }
    @AfterEach void clear(){
        db.update("delete from push_device");
        db.update("delete from favorite_league");
        db.update("delete from inbox_item");
        db.update("delete from football_event");
    }
    boolean stale(){
        var result=(Map<?,?>)app.getBean(InboxRepository.class).list(session,null,20);
        return (boolean)((Map<?,?>)result.get("meta")).get("stale");
    }
    @Test void independentScopes(){
        db.update("update publication set confirmed_at=now()");
        db.update("update publication set confirmed_at=now()-interval '121 seconds' where scope='details:1'");
        writer.publish(1,"demo","DETAIL",1,EventKind.RED_CARD,"card",null,"{}");
        assertTrue(stale());
        db.update("update publication set confirmed_at=now() where scope='details:1'");
        db.update("update publication set confirmed_at=now()-interval '121 seconds' where scope='details:4'");
        assertFalse(stale());
        db.update("insert into favorite_league(account_id,league_id) values(?,2)",owner);
        assertTrue(stale());
        db.update("update publication set confirmed_at=now() where scope='details:4'");
        assertFalse(stale());
        db.update("update publication set confirmed_at=now()-interval '121 seconds' where scope='fixtures'");
        assertTrue(stale());
        db.update("update publication set confirmed_at=now()");
        assertFalse(stale());
    }
    @Test void obsoleteScore() throws Exception {
        writer.publish(1,"demo","SCHEDULE",1,EventKind.SCORE,"old",null,"{\"home\":1,\"away\":0}");
        var old=repo.claim(1).getFirst();
        var jwt=new Cookie("football_demo",app.getBean(JwtService.class).issue(session));
        var device=new Cookie("push_demo",secret);
        String path="/api/v1/push/deliveries/";
        mvc.perform(get(path+old.id()).cookie(device,jwt)).andExpect(status().isOk());
        repo.complete(old,503,0);
        writer.publish(1,"demo","SCHEDULE",2,EventKind.CORRECTION,"fixed",null,"{\"home\":0,\"away\":0}");
        var jobs=repo.claim(5);
        assertEquals(1,jobs.size());
        mvc.perform(get(path+jobs.getFirst().id()).cookie(device,jwt)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.body").value(org.hamcrest.Matchers.containsString("0–0")));
        db.update("update delivery set status='ACCEPTED' where id=?",old.id());
        mvc.perform(get(path+old.id()).cookie(device,jwt)).andExpect(status().isNotFound());
        assertEquals(2,db.queryForObject("select count(*) from inbox_item",Integer.class));
    }
    @Test void mutePermanentlyCancels(){
        var prefs=app.getBean(PreferenceRepository.class);
        for(int i=0;i<3;i++){
            writer.publish(1,"demo","SCHEDULE",i,EventKind.SCORE,"mute"+i,null,"{}");
            if(i>0){
                var job=repo.claim(1).getFirst();
                if(i==2)repo.complete(job,503,0);
            }
            assertTrue(prefs.save(owner,EventKind.SCORE,false,2*i));
            assertTrue(prefs.save(owner,EventKind.SCORE,true,2*i+1));
            assertTrue(repo.claim(5).isEmpty());
        }
        writer.publish(1,"demo","DETAIL",4,EventKind.RED_CARD,"other",null,"{}");
        assertEquals(1,repo.claim(5).size());
        assertEquals(3,db.queryForObject("select count(*) from delivery where status='CANCELLED'",Integer.class));
        assertEquals(4,db.queryForObject("select count(*) from inbox_item",Integer.class));
    }
    @Test void delayedReminder(){
        var due=Instant.now().minusSeconds(42).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        db.update("update fixture set kickoff_at=? where id=2",java.sql.Timestamp.from(due.plusSeconds(900)));
        var job=new ReminderScheduler(db,Clock.systemUTC());
        job.run(due.minusSeconds(1));
        job.run(due.plusSeconds(4));
        assertEquals(due,db.queryForObject("select due_at from delivery",java.sql.Timestamp.class).toInstant());
        assertEquals(due.plusSeconds(60),db.queryForObject("select deadline from delivery",java.sql.Timestamp.class).toInstant());
        assertTrue(repo.claim(1).isEmpty());
        db.update("update delivery set due_at=now()-interval '60 seconds',deadline=now(),status='ACCEPTED'");
        assertEquals(0,db.queryForObject("select count(*) from delivery l join push_device d on d.id=l.device_id where "+DeliveryRepository.VALID,Integer.class));
    }
}
