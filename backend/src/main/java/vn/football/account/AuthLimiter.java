package vn.football.account;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class AuthLimiter {
    static class Limited extends RuntimeException {
        final int seconds;
        Limited(int seconds){this.seconds=seconds;}
    }
    private final JdbcTemplate db;
    AuthLimiter(JdbcTemplate db){this.db=db;}

    private boolean reserve(String scope,String key,int seconds,int maximum) {
        db.update("delete from auth_limit where scope=? and window_start<=now()-make_interval(secs=>?)",scope,seconds);
        // Each reservation is serialized by the caller, including the first one.
        return db.update("""
            insert into auth_limit(scope,key_hash,window_start,count)
            values(?,?,coalesce((select window_start from auth_limit where scope=? and key_hash=?),now()),1)
            on conflict(scope,key_hash,window_start) do update set count=auth_limit.count+1 where auth_limit.count<?
            """,scope,AccountRepository.digest(key),scope,AccountRepository.digest(key),maximum)>0;
    }
    private void lock(String scope,String key) {
        db.queryForList("select pg_advisory_xact_lock(hashtextextended(?,1))",scope+key);
    }

    @Transactional
    public boolean mail(String email,String ip) {
        lock("mail-ip",ip);
        if (!reserve("mail-ip",ip,3600,20)) throw new Limited(3600);
        lock("mail",email);
        return reserve("gap",email,60,1) && reserve("mail",email,3600,3);
    }

    @Transactional(noRollbackFor=Limited.class)
    public void login(String email,String ip) {
        lock("login-ip",ip);
        boolean allowed=reserve("login-ip",ip,900,30);
        if (allowed) {
            lock("login",email);
            allowed=reserve("login",email,900,5);
        }
        if (!allowed) {
            AuthTelemetry.limited(900);
            throw new Limited(900);
        }
    }

    public void success(String email,String ip) {
        db.update("update auth_limit set count=greatest(0,count-1) where (scope='login' and key_hash=?) or (scope='login-ip' and key_hash=?)",
            AccountRepository.digest(email),AccountRepository.digest(ip));
    }
}
