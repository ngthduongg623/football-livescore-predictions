package vn.football.notifications;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DeliveryRepository {
    final JdbcTemplate db;
    public JdbcTemplate database(){return db;}
    public DeliveryRepository(JdbcTemplate db){this.db=db;}
    record Job(UUID id,UUID device,long generation,Instant due,int attempt){}
    static final String VALID="""
        d.enabled and d.generation=l.generation and l.deadline>clock_timestamp() and
        ((l.digest_date is not null and d.sid is null) or
        (l.event_id is not null and exists(
            select from login_session s join inbox_item i on i.account_id=s.account_id
            join football_event e on e.id=i.event_id
            where i.id=l.inbox_id and s.sid=d.sid and s.revoked_at is null and s.expires_at>clock_timestamp()
            and not exists(
                select from football_event newer
                where e.scope='SCHEDULE' and e.kind in ('SCORE','CORRECTION')
                  and newer.fixture_id=e.fixture_id and newer.provider=e.provider and newer.scope=e.scope
                  and newer.revision>e.revision and newer.kind in ('SCORE','CORRECTION')
            )
            and not exists(select from event_preference p where p.account_id=s.account_id and p.kind=e.kind and not p.enabled))))
        """;
    List<Job> claim(int limit){
        return db.query("""
            with batch as (
                select l.id from delivery l join push_device d on d.id=l.device_id
                where l.status in ('PENDING','SENDING') and l.due_at<=now() and l.due_at+interval '40 seconds'>now()
                    and (l.lease_until is null or l.lease_until<=now()) and %s
                order by l.due_at,l.id limit ? for update of l skip locked
            ) update delivery l set status='SENDING',attempt=attempt+1,lease_until=now()+interval '10 seconds'
            from batch where l.id=batch.id returning l.id,l.device_id,l.generation,l.due_at,l.attempt
            """.formatted(VALID),(r,n)->new Job(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getLong(3),
                r.getTimestamp(4).toInstant(),r.getInt(5)),limit);
    }
    void complete(Job j,int code,long retry){
        if(code==404||code==410){
            db.update("""
                with gone as (delete from push_challenge where device_id=? and generation=? returning device_id)
                update push_device set enabled=false,generation=generation+1 where id=? and generation=?
                """,j.device,j.generation,j.device,j.generation);
        }
        boolean again=code==429||code>=500;
        db.update("""
            update delivery set status=case when ? then 'ACCEPTED'
                when ? and clock_timestamp()+make_interval(secs=>?)<due_at+interval '40 seconds'
                then 'PENDING' else 'CANCELLED' end,
                lease_until=clock_timestamp()+make_interval(secs=>?)
            where id=? and status='SENDING' and attempt=?
            """,code>=200&&code<300,again,retry,retry,j.id,j.attempt);
    }
}
