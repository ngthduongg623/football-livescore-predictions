package vn.football.notifications;

import java.time.*;
import java.sql.Timestamp;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Profile;

@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="football.ingestion.enabled",havingValue="true")
@Component
@Profile("real & !production & !prod & !coverage & !probe & !free")
public class ReminderScheduler {
    private final JdbcTemplate db;
    private final Clock clock;
    private Instant last;
    @org.springframework.beans.factory.annotation.Autowired
    public ReminderScheduler(JdbcTemplate db){this(db,Clock.systemUTC());}
    ReminderScheduler(JdbcTemplate db,Clock clock){ this.db=db; this.clock=clock; }

    @Scheduled(fixedDelay=5000)
    @Transactional
    public void tick(){run(clock.instant());}

    public void run(Instant now) {
        var time=Timestamp.from(now);
        var since=Timestamp.from(last==null?now:last.isBefore(now.minusSeconds(10))?now:last);
        last=now;
        db.update("""
            update reminder r set status='CANCELLED' where status='PENDING' and
            (due_at<? or not exists(select from fixture f where f.id=r.fixture_id and f.status='SCHEDULED' and f.kickoff_at=r.kickoff_at))
            """,since);
        db.update("""
            insert into reminder(fixture_id,kickoff_at,due_at)
            select id,kickoff_at,kickoff_at-interval '15 minutes' from fixture
            where status='SCHEDULED' and kickoff_at>=?::timestamptz+interval '15 minutes'
            and (provider='demo' or exists(select from publication p join import_run r on r.id=p.import_id
              join provider_batch b using(batch_id) where b.status='ACTIVE' and b.provider='highlightly' and p.import_id=fixture.schedule_import))
            on conflict(fixture_id,kickoff_at) do update set status='PENDING' where reminder.status='CANCELLED'
            """,since);
        var due=db.queryForList("""
            update reminder r set status='SENT' from fixture f where r.fixture_id=f.id and r.status='PENDING'
            and (f.provider='demo' or exists(select from publication p join import_run ir on ir.id=p.import_id
              join provider_batch b using(batch_id) where b.status='ACTIVE' and b.provider='highlightly' and p.import_id=f.schedule_import))
            and r.due_at between ? and ? and f.status='SCHEDULED' and f.kickoff_at=r.kickoff_at
            returning f.id,f.kickoff_at,r.due_at,case when f.provider='demo' then 'demo' else 'highlightly' end provider
            """,since,time);
        for(var row:due){
            var at=((Timestamp)row.get("kickoff_at")).toInstant();
            new InboxWriter(db).publish((long)row.get("id"),(String)row.get("provider"),"REMINDER",at.getEpochSecond(),
                EventKind.REMINDER_15,at.toString(),null,"{\"kickoff\":\""+at+"\"}",((Timestamp)row.get("due_at")).toInstant());
        }
    }
}
