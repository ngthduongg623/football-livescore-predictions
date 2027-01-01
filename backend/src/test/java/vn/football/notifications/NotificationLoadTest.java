package vn.football.notifications;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.football.security.*;
import static org.junit.jupiter.api.Assertions.*;

class NotificationLoadTest extends WebFixture {
    private JdbcTemplate db;
    private void publish(int revision){
        new TransactionTemplate(app.getBean(PlatformTransactionManager.class)).executeWithoutResult(tx ->
            new InboxWriter(db).publish(1,"demo","SCHEDULE",revision,EventKind.SCORE,"load"+revision,null,"{}"));
    }

    @Test void fanout() throws Exception {
        db=app.getBean(JdbcTemplate.class);
        var repo=app.getBean(DeliveryRepository.class);
        db.update("insert into user_account(email_key,password_hash,verified_at) select 'load'||n||'@example.org','test',now() from generate_series(1,1000) n");
        db.update("insert into favorite_league(account_id,league_id) select id,1 from user_account");
        db.update("insert into login_session(account_id,issued_at,expires_at) select id,now(),now()+interval '30 minutes' from user_account");
        db.update("""
            insert into push_device(device_token_hash,endpoint,p256dh,auth,enabled,sid)
            select sha256(convert_to(sid::text,'UTF8')),'https://example.invalid/'||sid,
                decode(repeat('01',65),'hex'),decode(repeat('02',16),'hex'),true,sid from login_session
            """);
        var received=ConcurrentHashMap.<UUID>newKeySet();
        var attempts=new java.util.concurrent.atomic.AtomicInteger();
        PushWorker.Transport sink=(job,row)->{
            attempts.incrementAndGet();
            assertTrue(received.add(job.id()));
            return new PushWorker.Result(201,0);
        };
        int fast=0;
        long origin=System.nanoTime();
        for(int n=1;n<=20;n++){
            TimeUnit.NANOSECONDS.sleep(origin+(n-1)*10_000_000_000L-System.nanoTime());
            long start=System.nanoTime();
            publish(n);
            long queued=System.nanoTime()-start;
            if(queued<=5_000_000_000L)fast+=1000;
            while(received.size()<1000*n){
                Thread.sleep(500);
                PushWorker.dispatch(repo,sink);
                assertTrue(System.nanoTime()-start<40_000_000_000L);
            }
            // Earlier batches may already have been purged by RetentionJob.
            assertEquals(1000,db.queryForObject("""
                select count(distinct (device_id,event_id)) from delivery d join football_event e on e.id=d.event_id
                where e.event_key=? and d.status='ACCEPTED'
                """,Integer.class,"load"+n));
            System.out.printf("load n=%d queued_us=%d done_ms=%d%n",n,queued/1000,(System.nanoTime()-start)/1000000);
        }
        assertTrue(fast>=19000);
        assertEquals(20000,received.size());
        assertEquals(20000,db.queryForObject("select count(distinct (account_id,event_id)) from inbox_item",Integer.class));
        assertEquals(20000,attempts.get());
        publish(20);
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
            var a=pool.submit(()->publish(21));
            var b=pool.submit(()->publish(22));
            a.get();
            b.get();
        }
        assertEquals(1000,db.queryForObject("select count(*) from (select account_id from inbox_item group by account_id having min(seq)=1 and max(seq)=22 and count(distinct seq)=22) x",Integer.class));
        // Offline during two publications. Resume only after their deadlines.
        db.update("update delivery set due_at=now()-interval '61 seconds',deadline=now()-interval '1 second' where status='PENDING'");
        PushWorker.dispatch(repo,sink);
        assertEquals(20000,received.size());
        publish(23);
        for(int i=0;i<32 && received.size()<21000;i++)PushWorker.dispatch(repo,sink);
        assertEquals(21000,received.size());
        assertEquals(23000,db.update("update inbox_item set created_at=now()-interval '720 hours',expires_at=now()"));
        app.getBean(RetentionJob.class).cleanInbox();
        assertEquals(0,db.queryForObject("select count(*) from inbox_item",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from delivery",Integer.class));
        assertEquals(23,db.queryForObject("select count(*) from football_event where event_key like 'load%'",Integer.class));
    }
}
