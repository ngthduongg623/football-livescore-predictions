package vn.football.security;

import java.sql.*;
import java.time.*;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class SessionRepository {
    public record Session(UUID sid, UUID accountId, UUID viewId, Instant issued, Instant expires) {}
    private final JdbcTemplate db;
    private final Clock clock;
    public SessionRepository(JdbcTemplate db,org.springframework.beans.factory.ObjectProvider<Clock> clocks) {
        this.db=db;
        this.clock=clocks.getIfAvailable(Clock::systemUTC);
    }

    @Transactional
    public Session lockCurrent(Session principal) {
        var current=lock(principal.accountId(),principal.sid(),principal.viewId(),clock.instant());
        // Both row locks may have waited past the expiry checked by the filter.
        if (!clock.instant().isBefore(current.expires())) throw new SecurityException();
        return current;
    }

    @Transactional
    public void logout(Session principal) {
        var current=lockCurrent(principal);
        db.update("update login_session set revoked_at=? where account_id=? and sid=? and view_id=?",
            Timestamp.from(clock.instant()),current.accountId(),current.sid(),current.viewId());
        detachExpired(db);
    }

    private Session map(ResultSet rs, int row) throws SQLException {
        return new Session(rs.getObject("sid", UUID.class), rs.getObject("account_id", UUID.class),
            rs.getObject("view_id", UUID.class), rs.getTimestamp("issued_at").toInstant(),
            rs.getTimestamp("expires_at").toInstant());
    }

    // Serialize session changes without blocking the FK check of an inbox writer
    // that already holds account_inbox. No session operation changes the owner key.
    private void owner(UUID id) {
        if (db.queryForList("select id from user_account where id=? and verified_at is not null for no key update",id).isEmpty())
            throw new SecurityException();
    }

    @Transactional
    public Session issue(UUID account, Instant now) {
        owner(account);
        var start = Instant.ofEpochSecond(now.getEpochSecond());
        return db.queryForObject("""
            insert into login_session(account_id,issued_at,expires_at) values(?,?,?) returning *
            """, this::map,account,Timestamp.from(start),Timestamp.from(start.plusSeconds(1800)));
    }

    public Session active(UUID account, UUID sid, Instant now) {
        return read(account,sid,now,false);
    }

    private Session read(UUID account, UUID sid, Instant now, boolean lock) {
        var time = Timestamp.from(now);
        return db.query("""
            select * from login_session where account_id=? and sid=? and revoked_at is null
            and issued_at<=? and expires_at>?
            """ + (lock ? " for update" : ""),this::map,account,sid,time,time)
            .stream().findFirst().orElseThrow(SecurityException::new);
    }

    public static class Changed extends SecurityException {}

    @Transactional
    public Session lock(UUID account, UUID sid, UUID view, Instant now) {
        owner(account);
        var session = read(account,sid,now,true);
        if (!session.viewId().equals(view)) throw new Changed();
        return session;
    }

    @Transactional
    public void revoke(UUID account, UUID sid, UUID view, Instant now) {
        lock(account,sid,view,now);
        db.update("update login_session set revoked_at=? where account_id=? and sid=?",Timestamp.from(now),account,sid);
        detachExpired(db);
    }

    // Also called by the periodic sweep when no tab remains open.
    public static void detachExpired(JdbcTemplate db) {
        db.update("""
            delete from push_challenge c using login_session s where c.expires_at<=now() and c.sid=s.sid
              or (c.sid=s.sid and least(s.expires_at,s.revoked_at)<=clock_timestamp())
            """);
        db.update("""
            delete from push_challenge c using push_device d,login_session s
            where c.device_id=d.id and d.sid=s.sid and least(s.expires_at,s.revoked_at)<=clock_timestamp()
            """);
        db.update("""
            with detached as (
                update push_device d set sid=null,generation=generation+1,
                  awaiting_first_digest=true,
                  last_cutoff=least(s.expires_at,s.revoked_at),changed_at=least(s.expires_at,s.revoked_at)
                from login_session s where d.sid=s.sid and least(s.expires_at,s.revoked_at)<=clock_timestamp()
                returning d.id
            ) update delivery set status='CANCELLED' where device_id in(select id from detached) and deadline>now()
            """);
    }

    @Transactional
    public void revokeAll(UUID account, Instant now) {
        owner(account);
        db.update("update login_session set revoked_at=? where account_id=? and revoked_at is null",Timestamp.from(now),account);
        detachExpired(db);
    }
}
