package vn.football.notifications;

import java.time.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import vn.football.security.SessionRepository;

@Component
@ConditionalOnWebApplication
public class DigestScheduler {
    private final JdbcTemplate db;
    private final Clock clock;
    private final boolean active;
    DigestScheduler(JdbcTemplate db,Clock clock,DeviceService service){
        this.db=db;this.clock=clock;active=service.supported();
    }
    @Scheduled(fixedDelay=5000)
    @Transactional
    public void tick(){
        if(active)run(clock.instant());
    }
    void run(Instant now){
        SessionRepository.detachExpired(db);
        var local=now.atZone(ZoneId.of("Asia/Ho_Chi_Minh"));
        var day=local.toLocalDate();
        var due=local.withSecond(0).withNano(0).toInstant();
        if(now.isAfter(due.plusSeconds(10)))return;
        var stamp=Timestamp.from(due);
        db.query("""
            select id,generation,last_cutoff,awaiting_first_digest from push_device d
            where enabled and sid is null and guest_time=? and changed_at<=?
              and (last_cutoff is null or last_cutoff<?)
              and not exists(select from delivery where device_id=d.id and digest_date=?)
            order by id for update skip locked
            """,r->{
                var id=r.getObject(1,UUID.class);
                var previous=r.getTimestamp(3);
                var earliest=Timestamp.from(due.minus(Duration.ofDays(1)));
                var start=previous==null || (r.getBoolean("awaiting_first_digest") && previous.before(earliest)) ? earliest : previous;
                String body=summary(start,stamp);
                if(body!=null)db.update("""
                    insert into delivery(device_id,generation,digest_date,due_at,deadline,digest_start,digest_body)
                    values(?,?,?,?,?::timestamptz+interval '60 seconds',?,?) on conflict do nothing
                    """,id,r.getLong(2),day,stamp,stamp,start,body);
                db.update("update push_device set last_cutoff=?,awaiting_first_digest=false where id=?",stamp,id);
            },local.toLocalTime().withSecond(0).withNano(0),stamp,stamp,day);
    }

    String summary(Timestamp start,Timestamp end){
        var scores=db.queryForList("""
            with finished as (
                select fixture_id,provider,min(confirmed_at) first_at from football_event
                where kind='FINISHED' and confirmed_at<=? group by fixture_id,provider having min(confirmed_at)>?
            )
            select e.context->>'home' home,e.context->>'away' away,e.after_state->>'home' h,e.after_state->>'away' a,
              e.provider from finished x join fixture f on f.id=x.fixture_id
            join lateral (select * from football_event where fixture_id=x.fixture_id and provider=x.provider
                and scope='SCHEDULE' and confirmed_at<=? order by confirmed_at desc,received_at desc limit 1) e on true
            where e.after_state->>'status'='FINISHED' and (e.provider='demo' or exists(
                select from publication p join import_run i on i.id=p.import_id join provider_batch b using(batch_id)
                where f.schedule_import=p.import_id and b.provider=e.provider and b.status='ACTIVE'))
            order by x.first_at desc,x.fixture_id
            """,end,start,end);
        if(scores.isEmpty())return null;
        var body=new StringBuilder(scores.getFirst().get("provider").equals("demo")?"Dữ liệu mẫu · ":"");
        body.append(scores.size()).append(" trận kết thúc");
        if(db.queryForObject("""
            select exists(select from publication p where p.scope like 'fixtures%' and p.provider=?
              and (p.confirmed_at<?::timestamptz-interval '120 seconds' or exists(
                select from import_run r where r.provider=p.provider and r.scope=p.scope and r.id>p.import_id and r.status='FAILED')))
            """,Boolean.class,scores.getFirst().get("provider"),end))body.append(" · Kết quả chưa đầy đủ");
        for(var row:scores){
            String score=row.get("h")==null||row.get("a")==null?"Chưa có dữ liệu":row.get("h")+"–"+row.get("a");
            body.append("\n").append(row.get("home")).append(" ").append(score).append(" ").append(row.get("away"));
        }
        return body.toString();
    }
}
