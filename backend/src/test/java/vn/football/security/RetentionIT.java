package vn.football.security;

import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

class RetentionIT extends WebFixture {
    @Test void retentionBoundaries() {
        var db=app.getBean(JdbcTemplate.class);
        var now=Instant.parse("2030-01-03T00:00:00Z");
        var clock=Clock.fixed(now,ZoneOffset.UTC);
        var id=db.queryForObject("""
            insert into user_account(email_key,verified_at,password_hash) values('a@test.local',now(),'hash') returning id
            """,UUID.class);
        db.update("""
            insert into user_account(email_key,created_at) values
              ('old@test.local','2030-01-01 00:00+00'),('new@test.local','2030-01-01 00:00:01+00')
            """);
        db.update("insert into favorite_team(account_id,team_id) values (?,1)",id);
        db.update("insert into favorite_fixture(account_id,fixture_id) values (?,1)",id);
        var repo=app.getBean(SessionRepository.class);
        repo.issue(id,now.minusSeconds(86400+1800));
        var live=repo.issue(id,now);
        var revoked=repo.issue(id,now.minusSeconds(90000));
        repo.revoke(id,revoked.sid(),revoked.viewId(),now.minusSeconds(89999));
        db.update("""
            insert into mail_job(account_id,purpose,state,next_try_at)
            select id,'VERIFY','SENT','2030-01-02 00:00:01+00' from user_account where verified_at is null
            """);
        db.update("""
            insert into mail_job(account_id,purpose,state,next_try_at) values (?,'RESET','SENT','2030-01-02 00:00+00')
            """,id);
        db.update("""
            insert into mail_challenge(account_id,purpose,job_id,attempt_no,token_hash,expires_at,state)
            select account_id,purpose,id,1,sha256(id::text::bytea),next_try_at,'ACTIVE' from mail_job
            """);
        var job=new RetentionJob(db,clock);
        job.clean();
        job.clean();
        assertEquals(2,db.queryForObject("select count(*) from user_account",Integer.class));
        assertEquals(live.sid(),db.queryForObject("select sid from login_session",UUID.class));
        for(var table:new String[]{"mail_job","mail_challenge","favorite_team","favorite_fixture"})
            assertEquals(1,db.queryForObject("select count(*) from "+table,Integer.class));
        new RetentionJob(db,Clock.offset(clock,Duration.ofSeconds(1))).clean();
        assertEquals(1,db.queryForObject("select count(*) from user_account",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from mail_job",Integer.class));
    }
}
