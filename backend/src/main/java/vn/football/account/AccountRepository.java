package vn.football.account;

import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class AccountRepository {
    record Account(UUID id,String email,String hash) {}
    private final JdbcTemplate db;

    AccountRepository(JdbcTemplate db) { this.db=db; }

    static byte[] digest(String text) {
        try { return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    Account find(String email) {
        return db.query("select id,email_key,password_hash from user_account where email_key=?",
            (rs,i)->new Account(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3)),email)
            .stream().findFirst().orElse(null);
    }

    Account lock(UUID id) {
        return db.query("select id,email_key,password_hash from user_account where id=? for update",
            (rs,i)->new Account(id,rs.getString(2),rs.getString(3)),id).stream().findFirst().orElse(null);
    }

    @Transactional
    public void enqueue(String email, String purpose, boolean create) {
        // Serialize the absent-row case as well as replacement after 48h.
        db.queryForList("select pg_advisory_xact_lock(hashtextextended(?,0))",email);
        var existing=find(email);
        if (existing!=null && create) {
            lock(existing.id());
            if (db.queryForObject("""
                select exists(select 1 from user_account where id=? and verified_at is null
                    and created_at<=now()-interval '48 hours')
                """,Boolean.class,existing.id())) {
                db.update("delete from mail_challenge where account_id=?",existing.id());
                db.update("delete from mail_job where account_id=?",existing.id());
                db.update("delete from user_account where id=?",existing.id());
            } else return;
        }
        if (create) db.update("insert into user_account(email_key) values (?)",email);
        var current=find(email);
        if (current==null || lock(current.id())==null) return;
        db.update("""
            insert into mail_job(account_id,purpose)
            select id,? from user_account where id=? and
              ((?='RESET' and verified_at is not null) or
               (?='VERIFY' and verified_at is null and created_at>now()-interval '48 hours'))
            on conflict do nothing
            """,purpose,current.id(),purpose,purpose);
    }
}
