package vn.football.account;

import java.util.*;
import java.security.SecureRandom;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.football.security.SessionRepository;

@Service
class ChallengeService {
    static class InvalidLink extends RuntimeException {}
    record Delivery(UUID job,UUID account,String purpose,String email,int attempt,long generation,String token) {
        @Override public String toString(){return "Delivery[redacted]";}
    }
    private final SecureRandom random = new SecureRandom();
    private final JdbcTemplate db;
    private final AccountRepository accounts;
    private final SessionRepository sessions;
    ChallengeService(JdbcTemplate db, AccountRepository accounts, SessionRepository sessions){
        this.db=db; this.accounts=accounts; this.sessions=sessions;
    }

    @Transactional
    public Delivery claim() {
        var owners=db.queryForList("""
            select a.id from user_account a join mail_job j on j.account_id=a.id
            where (j.state in ('QUEUED','RETRY') and j.next_try_at<=now())
               or (j.state='LEASED' and j.lease_until<=now())
            order by j.next_try_at limit 1 for update of a skip locked
            """,UUID.class);
        if(owners.isEmpty()) return null;
        var owner=owners.getFirst();
        var row=db.queryForMap("""
            select j.*,a.email_key,a.created_at from mail_job j join user_account a on a.id=j.account_id
            where j.account_id=? and j.state in ('QUEUED','RETRY','LEASED')
            order by j.next_try_at limit 1 for update of j
            """,owner);
        var id=(UUID)row.get("id");
        int attempt=(int)row.get("attempts")+1;
        db.update("update mail_challenge set state='INVALIDATED',invalidated_at=now() where job_id=? and state='PENDING'",id);
        if(attempt>4 || db.update("""
            update mail_job j set state='LEASED', attempts=?, lease_until=now()+interval '60 seconds'
            from user_account a where j.id=? and a.id=j.account_id and
            ((j.purpose='VERIFY' and a.verified_at is null and a.created_at>now()-interval '48 hours')
             or (j.purpose='RESET' and a.verified_at is not null))
            """,attempt,id)==0) {
            db.update("update mail_job set state='FAILED',next_try_at=clock_timestamp(),lease_until=null where id=?",id);
            return null;
        }
        byte[] bytes=new byte[32];
        random.nextBytes(bytes);
        String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("""
            insert into mail_challenge(account_id,purpose,job_id,attempt_no,token_hash,expires_at,state)
            select j.account_id,j.purpose,j.id,j.attempts,?,
              case when j.purpose='RESET' then now()+interval '15 minutes'
              else least(now()+interval '24 hours',a.created_at+interval '48 hours') end,'PENDING'
            from mail_job j join user_account a on a.id=j.account_id where j.id=?
            """, AccountRepository.digest(token),id);
        return new Delivery(id,owner,(String)row.get("purpose"),(String)row.get("email_key"),
            attempt,(long)row.get("generation"),token);
    }

    // Avoid sending a queued link after a reset cancelled it. finish() rechecks after SMTP.
    boolean stillLeased(Delivery d) {
        return db.queryForObject("""
            select exists(select from mail_job j join mail_challenge c on c.job_id=j.id
                where j.id=? and j.account_id=? and j.state='LEASED' and j.attempts=?
                and j.lease_until>clock_timestamp() and c.attempt_no=j.attempts
                and c.state='PENDING' and c.expires_at>clock_timestamp())
            """,Boolean.class,d.job(),d.account(),d.attempt());
    }

    @Transactional
    public void finish(Delivery d,boolean sent) {
        var owner=accounts.lock(d.account());
        if(owner==null || (owner.hash()==null)!=d.purpose().equals("VERIFY")) return;
        if(db.queryForList("""
            select id from mail_job j where id=? and account_id=? and purpose=? and attempts=? and generation=?
              and state='LEASED' and lease_until>clock_timestamp()
              and not exists(select 1 from mail_job n where n.account_id=j.account_id
                 and n.purpose=j.purpose and n.generation>j.generation) for update
            """,d.job(),d.account(),d.purpose(),d.attempt(),d.generation()).isEmpty()) return;
        var pending=db.queryForList("""
            select id from mail_challenge where job_id=? and attempt_no=? and token_hash=?
            and state='PENDING' and expires_at>clock_timestamp() for update
            """,UUID.class,d.job(),d.attempt(),AccountRepository.digest(d.token()));
        if(sent && !pending.isEmpty()) {
            db.update("""
                update mail_challenge set state='INVALIDATED',invalidated_at=now()
                where account_id=? and purpose=? and state='ACTIVE'
                """,d.account(),d.purpose());
            db.update("update mail_challenge set state='ACTIVE' where id=?",pending.getFirst());
            db.update("update mail_job set state='SENT',next_try_at=clock_timestamp(),lease_until=null where id=?",d.job());
        } else {
            db.update("update mail_challenge set state='INVALIDATED',invalidated_at=now() where job_id=? and state='PENDING'",d.job());
            db.update("""
                update mail_job set state=case when attempts>=4 then 'FAILED' else 'RETRY' end,
                    next_try_at=clock_timestamp()+make_interval(mins=>case attempts when 1 then 1 when 2 then 5 when 3 then 15 else 0 end),
                    lease_until=null where id=?
                """,d.job());
        }
    }

    // All consumers serialize on the account, then jobs, challenges and sessions.
    @Transactional
    public void consume(String token,String purpose,String hash) {
        var digest=AccountRepository.digest(token);
        var ids=db.queryForList("select account_id from mail_challenge where token_hash=? and purpose=?",UUID.class,digest,purpose);
        if(ids.isEmpty()) throw new InvalidLink();
        var id=ids.getFirst();
        var owner=accounts.lock(id);
        boolean verify=purpose.equals("VERIFY");
        if(owner==null || (owner.hash()==null)!=verify) throw new InvalidLink();
        db.queryForList("select id from mail_job where account_id=? and purpose=? for update",id,purpose);
        if(db.update("""
            update mail_challenge set state='CONSUMED',consumed_at=clock_timestamp()
            where account_id=? and token_hash=? and purpose=? and state='ACTIVE' and expires_at>clock_timestamp()
            """,id,digest,purpose)!=1) throw new InvalidLink();
        db.update("""
            update mail_job set state='CANCELLED',next_try_at=clock_timestamp(),lease_until=null
            where account_id=? and purpose=? and state in ('QUEUED','RETRY','LEASED')
            """,id,purpose);
        db.update("""
            update mail_challenge set state='INVALIDATED',invalidated_at=now()
            where account_id=? and purpose=? and state='PENDING'
            """,id,purpose);
        db.update("update user_account set password_hash=?,verified_at=coalesce(verified_at,now()) where id=?",hash,id);
        if(!verify) sessions.revokeAll(id, Instant.now());
    }
}
