package vn.football.security;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@EnableScheduling
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
public class RetentionJob {
    private final JdbcTemplate db;
    private final Clock clock;
    RetentionJob(JdbcTemplate db,Clock clock) { this.db=db; this.clock=clock; }

    @Scheduled(fixedDelay=60000,initialDelay=60000)
    @Transactional
    public void cleanInbox() {
        SessionRepository.detachExpired(db);
        db.update("delete from push_challenge where expires_at<=now()");
        db.update("delete from delivery where deadline<=now() and (digest_date is null or digest_date<(now() at time zone 'Asia/Ho_Chi_Minh')::date)");
        db.update("delete from inbox_item where expires_at<=now()");
    }

    @Scheduled(fixedDelay=3600000,initialDelay=60000)
    @Transactional
    public void clean() {
        var now=clock.instant();
        var cutoff=Timestamp.from(now.minus(Duration.ofHours(24)));
        var expired=Timestamp.from(now.minus(Duration.ofHours(48)));
        // Skip owners currently being verified or reset. Never cascade into favorites.
        var owners=db.queryForList("""
            select id from user_account where verified_at is null and created_at<=?
            order by id for update skip locked
            """,UUID.class,expired).toArray(UUID[]::new);
        if(owners.length>0) {
            db.update("delete from mail_challenge where account_id=any(?::uuid[])",(Object)owners);
            db.update("delete from mail_job where account_id=any(?::uuid[])",(Object)owners);
            db.update("delete from user_account where id=any(?::uuid[]) and verified_at is null",(Object)owners);
        }
        db.update("delete from login_session where least(expires_at,revoked_at)<=?",cutoff);
        db.update("delete from mail_challenge where least(expires_at,consumed_at,invalidated_at)<=?",cutoff);
        // For terminal states next_try_at records completion. Keep the parent until
        // the last challenge has also passed its retention window.
        db.update("""
            delete from mail_job j where state in ('SENT','FAILED','CANCELLED') and next_try_at<=?
                and not exists(select from mail_challenge c where c.job_id=j.id)
            """,cutoff);
        db.update("""
            delete from auth_limit where window_start<=?::timestamptz-make_interval(secs=>
                case scope when 'gap' then 60 when 'login' then 900 when 'login-ip' then 900 else 3600 end)
            """,Timestamp.from(now));
    }
}
