package vn.football.account;

import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;

@Component
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
class AuthTelemetry {
    private static final org.slf4j.Logger log=LoggerFactory.getLogger(AuthTelemetry.class);
    private final JdbcTemplate db;
    AuthTelemetry(JdbcTemplate db) { this.db=db; }

    // Deliberately discard provider errors. They can contain addresses and SMTP credentials.
    public static void smtpFailure(int attempt,Throwable ignored) {
        log.warn("smtp_failure attempt={}",attempt);
    }
    public static void queue(long pending,long seconds) {
        log.info("mail_queue pending={} oldest_seconds={}",pending,seconds);
    }
    public static void limited(int seconds) { log.warn("login_limited seconds={}",seconds); }

    @Scheduled(fixedDelay=60000,initialDelay=30000)
    public void sample() {
        db.query("""
            select count(*),greatest(0,extract(epoch from now()-min(queued_at)))::bigint
            from mail_job where state in ('QUEUED','RETRY','LEASED')
            """,rs->{ queue(rs.getLong(1),rs.getLong(2)); });
    }
}
