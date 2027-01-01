package vn.football.notifications;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.football.security.*;
import static org.junit.jupiter.api.Assertions.*;

class DeliveryTest extends WebFixture {
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void guestWindowAfterLogout(boolean reenable){
        var db=app.getBean(JdbcTemplate.class);
        var sessions=app.getBean(SessionRepository.class);
        var job=app.getBean(DigestScheduler.class);
        var devices=new DeviceService(db,app.getBean(AuthProperties.class),sessions,
            new org.springframework.mock.env.MockEnvironment().withProperty("football.push.enabled","true")
                .withProperty("football.push.public-key","A".repeat(87)));
        var owner=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values(?,'test',now()) returning id",UUID.class,"window"+reenable+"@test.org");
        var session=sessions.issue(owner,Instant.now());
        var device=db.queryForObject("""
            insert into push_device(device_token_hash,endpoint,p256dh,auth,enabled,guest_time,sid)
            values(?,'https://fcm.googleapis.com/window',?,?,true,'06:00',?) returning id
            """,UUID.class,DeviceService.hash(DeviceService.token()),new byte[65],new byte[16],session.sid());
        try{
            sessions.logout(session);
            // Age the return to guest before editing the setting, without sleeping.
            db.update("""
                update push_device set last_cutoff=last_cutoff-interval '48 hours',
                    changed_at=changed_at-interval '48 hours' where id=?
                """,device);
            var due=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.DAYS).plus(Duration.ofDays(1));
            if(reenable){
                devices.save(device,null,new DeviceService.Change(false,null,1L,null));
                var key=new byte[65];key[0]=4;
                var enc=Base64.getUrlEncoder().withoutPadding();
                var sub=new DeviceService.Subscription("https://fcm.googleapis.com/window",
                    new DeviceService.Keys(enc.encodeToString(key),enc.encodeToString(new byte[16])));
                devices.save(device,null,new DeviceService.Change(true,"07:00",2L,sub));
                var token=DeviceService.token();
                db.update("update push_challenge set challenge_hash=? where device_id=?",DeviceService.hash(token),device);
                devices.confirm(device,token);
            }else devices.save(device,null,new DeviceService.Change(true,"07:00",1L,null));
            var writer=new InboxWriter(db);
            int fixture=1;
            for(int hours:new int[]{-25,-23,1}){
                String key="window-"+fixture;
                writer.publish(fixture++,"demo","SCHEDULE",770,EventKind.FINISHED,key,null,"{\"status\":\"FINISHED\"}");
                db.update("update football_event set confirmed_at=? where event_key=?",java.sql.Timestamp.from(due.plusSeconds(hours*3600)),key);
            }
            job.run(due);
            devices.save(device,null,new DeviceService.Change(true,"09:00",devices.state(device,null).generation(),null));
            // Even a clock collision with the last cutoff must preserve a completed window.
            db.update("update push_device set changed_at=last_cutoff where id=?",device);
            job.run(due.plusSeconds(7200));
            job.run(due.plusSeconds(26*3600));
            assertEquals(List.of(due.minusSeconds(86400),due),db.query(
                "select digest_start from delivery where device_id=? order by due_at",(r,n)->r.getTimestamp(1).toInstant(),device));
            for(String body:db.queryForList("select digest_body from delivery where device_id=?",String.class,device))
                assertTrue(body.contains("1 trận kết thúc"),body);
        }finally{
            db.update("delete from push_device where id=?",device);
            db.update("delete from football_event where revision=770");
        }
    }
    @Test void digest() {
        var db=app.getBean(JdbcTemplate.class);
        var job=app.getBean(DigestScheduler.class);
        var cutoff=Instant.parse("2030-02-01T00:00:00Z");
        var t=java.sql.Timestamp.from(cutoff);
        var ids=db.queryForList("select id from fixture where status='FINISHED' order by id limit 10",Long.class);
        assertEquals(10,ids.size());
        var writer=new InboxWriter(db);
        for(long id:ids)writer.publish(id,"demo","SCHEDULE",201,EventKind.FINISHED,"end-"+id,null,
            id==ids.getLast()?"{\"status\":\"FINISHED\"}":"{\"status\":\"FINISHED\",\"home\":0,\"away\":1}");
        for(int i=1;i<=2;i++)writer.publish(1,"demo","SCHEDULE",201+i,EventKind.CORRECTION,"correct"+i,null,
            "{\"status\":\"FINISHED\",\"home\":"+i+",\"away\":1}");
        writer.publish(3,"demo","SCHEDULE",201,EventKind.POSTPONED,"delay",null,"{\"status\":\"POSTPONED\"}");
        writer.publish(2,"demo","SCHEDULE",201,EventKind.START,"playing",null,"{\"status\":\"FIRST_HALF\"}");
        db.update("update football_event set confirmed_at=? where revision between 201 and 203",t);
        var start=java.sql.Timestamp.from(cutoff.minusSeconds(86400));
        assertNull(job.summary(t,java.sql.Timestamp.from(cutoff.plusSeconds(60))));
        assertNull(job.summary(start,java.sql.Timestamp.from(cutoff.minusSeconds(1))));
        assertEquals(12,db.queryForObject("select count(distinct fixture_id) from football_event where revision between 201 and 203",Integer.class));
        var device=db.queryForObject("""
            insert into push_device(device_token_hash,endpoint,p256dh,auth,enabled,guest_time)
            values(?,'https://fcm.googleapis.com/b',?,?,true,'07:00') returning id
            """,UUID.class,DeviceService.hash(DeviceService.token()),new byte[65],new byte[16]);
        job.run(cutoff);
        String body=db.queryForObject("select digest_body from delivery where device_id=?",String.class,device);
        assertTrue(body.contains("10 trận") && body.contains("Chưa có dữ liệu") && body.contains("2–1"),body);
        assertTrue(body.contains("Kết quả chưa đầy đủ"));
        assertEquals(11,body.lines().count());
        assertEquals(1,body.lines().filter(line->line.contains("Chưa có dữ liệu")).count());
        db.update("update push_device set guest_time='08:00' where id=?",device);
        job.run(cutoff.plusSeconds(3600));
        job.run(cutoff.plusSeconds(90000));
        assertEquals(1,db.queryForObject("select count(*) from delivery where device_id=?",Integer.class,device));
        assertEquals(cutoff.plusSeconds(90000),db.queryForObject("select last_cutoff from push_device where id=?",java.sql.Timestamp.class,device).toInstant());
        // Return to guest at 06:30. Only the 06:40 finish belongs in the next digest.
        var next=cutoff.plusSeconds(172800);
        var logout=java.sql.Timestamp.from(next.minusSeconds(1800));
        db.update("update push_device set guest_time='07:00',awaiting_first_digest=true,last_cutoff=?,changed_at=? where id=?",logout,logout,device);
        db.update("update football_event set confirmed_at=? where event_key=?",java.sql.Timestamp.from(next.minusSeconds(2400)),"end-"+ids.get(1));
        db.update("update football_event set confirmed_at=? where event_key=?",java.sql.Timestamp.from(next.minusSeconds(1200)),"end-"+ids.get(2));
        job.run(next);
        assertTrue(db.queryForObject("select digest_body from delivery where device_id=? and due_at=?",String.class,device,java.sql.Timestamp.from(next)).contains("1 trận kết thúc"));
        db.update("update push_device set guest_time='08:00' where id=?",device);
        job.run(next.plusSeconds(3600));
        assertEquals(next,db.queryForObject("select last_cutoff from push_device where id=?",java.sql.Timestamp.class,device).toInstant());
        db.update("delete from push_device where id=?",device);
        db.update("delete from football_event where revision between 201 and 203");
    }
    @Test void pendingAcrossTenSessions(){
        var db=app.getBean(JdbcTemplate.class);
        var sessions=app.getBean(SessionRepository.class);
        var repo=app.getBean(DeliveryRepository.class);
        var owner=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values('pending@test.org','test',now()) returning id",UUID.class);
        var device=db.queryForObject("""
            insert into push_device(device_token_hash,endpoint,p256dh,auth,enabled,guest_time)
            values(?,'https://fcm.googleapis.com/pending',?,?,true,'08:15') returning id
            """,UUID.class,DeviceService.hash(DeviceService.token()),new byte[65],new byte[16]);
        var second=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values('guest-b@test.org','test',now()) returning id",UUID.class);
        db.update("insert into favorite_fixture(account_id,fixture_id) values(?,4)",owner);
        var writer=new InboxWriter(db);
        for(int i=0;i<10;i++){
            var session=sessions.issue(owner,Instant.now());
            app.getBean(DeviceService.class).bind(device,4L*i,session);
            writer.publish(4,"demo","SCHEDULE",i,EventKind.SCORE,"pending"+i,null,"{}");
            var job=repo.claim(1).getFirst();
            sessions.logout(session);
            var b=sessions.issue(second,Instant.now());
            app.getBean(DeviceService.class).bind(device,4L*i+2,b);
            assertTrue(repo.claim(1).isEmpty());
            repo.complete(job,201,1);
            sessions.logout(b);
            assertEquals("CANCELLED",db.queryForObject("select status from delivery where id=?",String.class,job.id()));
        }
        assertEquals(10,db.queryForObject("select count(*) from delivery where device_id=?",Integer.class,device));
        var next=sessions.issue(owner,Instant.now());
        app.getBean(DeviceService.class).bind(device,40L,next);
        writer.publish(4,"demo","SCHEDULE",11,EventKind.SCORE,"gone",null,"{}");
        repo.complete(repo.claim(1).getFirst(),410,0);
        assertFalse(db.queryForObject("select enabled from push_device where id=?",Boolean.class,device));
        for(int i=0;i<20;i++)writer.publish(4,"demo","SCHEDULE",12+i,EventKind.SCORE,"off-device"+i,null,"{}");
        assertEquals(11,db.queryForObject("select count(*) from delivery where device_id=?",Integer.class,device));
        db.update("delete from push_device where id=?",device);
    }
    @Test void receiverMatrix(){
        var db=app.getBean(JdbcTemplate.class);
        var owner=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values('matrix@test.org','test',now()) returning id",UUID.class);
        var session=app.getBean(SessionRepository.class).issue(owner,Instant.now());
        db.update("insert into favorite_fixture(account_id,fixture_id) values(?,2)",owner);
        db.update("""
            insert into push_device(device_token_hash,endpoint,p256dh,auth,enabled,sid)
            values(?,'https://example.invalid/matrix',?,?,true,?)
            """,DeviceService.hash(DeviceService.token()),new byte[65],new byte[16],session.sid());
        var prefs=app.getBean(PreferenceRepository.class);
        var repo=app.getBean(DeliveryRepository.class);
        var writer=new InboxWriter(db);
        var received=new java.util.concurrent.ConcurrentLinkedQueue<String>();
        PushWorker.Transport sink=(job,row)->{
            received.add(db.queryForObject("select kind from football_event e join delivery d on d.event_id=e.id where d.id=?",String.class,job.id()));
            return new PushWorker.Result(201,0);
        };
        int revision=500;
        for(var kind:EventKind.values()){
            String scope=switch(kind){
                case REMINDER_15 -> "REMINDER";
                case RED_CARD,PENALTY_AWARDED -> "DETAIL";
                default -> "SCHEDULE";
            };
            writer.publish(2,"demo",scope,++revision,kind,"enabled-"+kind,null,"{}");
            PushWorker.dispatch(repo,sink);
            assertEquals(kind.name(),received.poll());
            assertTrue(prefs.save(owner,kind,false,0));
            writer.publish(2,"demo",scope,++revision,kind,"disabled-"+kind,null,"{}");
            PushWorker.dispatch(repo,sink);
            assertTrue(prefs.save(owner,kind,true,1));
            PushWorker.dispatch(repo,sink);
            assertTrue(received.isEmpty(),kind.name());
            assertEquals(1,db.queryForObject("select count(*) from inbox_item i join football_event e on e.id=i.event_id where i.account_id=? and e.kind=?",Integer.class,owner,kind.name()));
        }
        db.update("delete from push_device where sid=?",session.sid());
        db.update("delete from favorite_fixture where account_id=?",owner);
    }

    @Test void personal() throws Exception {
        var db=app.getBean(JdbcTemplate.class);
        var owner=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values('worker@test.org','test',now()) returning id",UUID.class);
        var sessions=app.getBean(SessionRepository.class);
        var session=sessions.issue(owner,Instant.now());
        db.update("insert into favorite_league(account_id,league_id) values(?,1)",owner);
        db.update("""
            insert into push_device(device_token_hash,endpoint,p256dh,auth,enabled,sid)
            values(?,'https://fcm.googleapis.com/a',?,?,true,?)
            """,new byte[32],new byte[65],new byte[16],session.sid());
        var writer=new InboxWriter(db);
        int n=0;
        for(var kind:EventKind.values()){
            String scope=kind==EventKind.REMINDER_15?"REMINDER":kind==EventKind.CORRECTION?"DETAIL":"SCHEDULE";
            writer.publish(1,"demo",scope,++n,kind,"on"+n,null,"{}");
            db.update("insert into event_preference(account_id,kind,enabled,version) values(?,?,false,1)",owner,kind.name());
            // A later score on the same fixture would supersede the queued score.
            writer.publish(2,"demo",scope,++n,kind,"off"+n,null,"{}");
            db.update("update event_preference set enabled=true where account_id=?",owner);
        }
        assertEquals(10,db.queryForObject("select count(*) from inbox_item where account_id=?",Integer.class,owner));
        assertEquals(10,db.queryForObject("select count(*) from delivery where digest_date is null and status='PENDING'",Integer.class));
        var repo=app.getBean(DeliveryRepository.class);
        for(var kind:EventKind.values()){
            assertEquals(1,db.queryForObject("""
                select count(*) from delivery l join football_event e on e.id=l.event_id
                join push_device d on d.id=l.device_id
                where e.kind=? and e.event_key like 'on%%' and %s
                """.formatted(DeliveryRepository.VALID),Integer.class,kind.name()));
            assertEquals(0,db.queryForObject("select count(*) from inbox_item i join football_event e on i.event_id=e.id where i.account_id=? and e.kind=? and e.event_key like 'off%'",Integer.class,owner,kind.name()));
        }
        try(var pool=java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()){
            var a=pool.submit(()->repo.claim(10));
            var b=pool.submit(()->repo.claim(10));
            var jobs=new ArrayList<>(a.get());
            jobs.addAll(b.get());
            assertEquals(10,jobs.stream().map(DeliveryRepository.Job::id).distinct().count());
            repo.complete(jobs.get(0),429,50);
            repo.complete(jobs.get(1),503,1);
            assertEquals("CANCELLED",db.queryForObject("select status from delivery where id=?",String.class,jobs.get(0).id()));
            assertEquals("PENDING",db.queryForObject("select status from delivery where id=?",String.class,jobs.get(1).id()));
        }
        assertEquals(50,PushWorker.retry("50",1));
        sessions.logout(session);
        assertEquals(0,db.queryForObject("select count(*) from delivery where digest_date is null and status='SENDING'",Integer.class));
        assertTrue(db.queryForObject("select sid is null and last_cutoff is not null from push_device where enabled",Boolean.class));
    }
}
