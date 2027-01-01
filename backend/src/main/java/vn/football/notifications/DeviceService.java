package vn.football.notifications;

import java.net.URI;
import java.util.*;
import java.time.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import jakarta.servlet.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.env.Environment;
import vn.football.security.*;
import vn.football.security.SessionRepository.Session;

@Service
@ConditionalOnWebApplication
public class DeviceService {
    private final JdbcTemplate db;
    private final AuthProperties auth;
    private final SessionRepository sessions;
    final boolean supported;
    final String publicKey;
    public boolean supported(){return supported;}
    public String publicKey(){return publicKey;}
    private final Map<String,Integer> limits=new HashMap<>();
    private long minute;
    private static final SecureRandom RANDOM=new SecureRandom();

    DeviceService(JdbcTemplate db, AuthProperties auth, SessionRepository sessions, Environment env) {
        this.db=db;
        this.auth=auth;
        this.sessions=sessions;
        publicKey=env.getProperty("football.push.public-key","");
        supported=env.getProperty("football.push.enabled",Boolean.class,false) && publicKey.matches("[A-Za-z0-9_-]{87}");
    }

    static class Problem extends RuntimeException {
        final int status;
        final String code;
        Problem(int status,String code,String message){super(message);this.status=status;this.code=code;}
    }
    static Problem conflict(){return new Problem(409,"DEVICE_CHANGED","Thiết bị đã thay đổi. Hãy tải lại.");}
    static Problem invalid(){return new Problem(400,"INVALID_DEVICE","Thông tin đăng ký không hợp lệ.");}
    static String token(){
        byte[] bytes=new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    static byte[] hash(String value){
        if(value==null||!value.matches("[A-Za-z0-9_-]{43}"))throw invalid();
        try{return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));}
        catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    static boolean allowed(String endpoint){
        if(endpoint==null||endpoint.length()>2048)return false;
        try{
            URI u=URI.create(endpoint);
            return "https".equals(u.getScheme()) && u.getHost()!=null && u.getHost().equals(u.getRawAuthority())
                && Set.of("fcm.googleapis.com","updates.push.services.mozilla.com","web.push.apple.com").contains(u.getHost())
                && u.getRawPath().length()>1 && u.getFragment()==null;
        }catch(IllegalArgumentException e){return false;}
    }
    private synchronized void limit(String key,int max){
        long now=System.currentTimeMillis()/60000;
        if(now!=minute){minute=now;limits.clear();}
        if(limits.size()>=20000 || limits.merge(key,1,Integer::sum)>max)
            throw new Problem(429,"RATE_LIMIT","Quá nhiều yêu cầu. Hãy thử lại sau một phút.");
    }
    UUID identify(HttpServletRequest req,HttpServletResponse response){
        String name="push_"+auth.mode();
        for(Cookie cookie:Optional.ofNullable(req.getCookies()).orElse(new Cookie[0])){
            if(!name.equals(cookie.getName()))continue;
            var ids=db.queryForList("select id from push_device where device_token_hash=?",UUID.class,hash(cookie.getValue()));
            if(!ids.isEmpty()){
                UUID id=ids.getFirst();
                if(!req.getMethod().equals("GET"))limit(id.toString(),20);
                return id;
            }
        }
        if(response==null)throw new Problem(404,"UNKNOWN_DEVICE","Không tìm thấy thiết bị.");
        limit(req.getRemoteAddr(),120);
        var secret=token();
        Cookie c=new Cookie(name,secret);
        c.setPath("/api/v1/push");
        c.setHttpOnly(true);
        c.setSecure(auth.secure());
        c.setAttribute("SameSite","Strict");
        c.setMaxAge(31536000);
        response.addCookie(c);
        return db.queryForObject("insert into push_device(device_token_hash) values(?) returning id",UUID.class,hash(secret));
    }
    record State(boolean enabled,String guestTime,long generation,boolean bound,boolean pending){}
    State state(UUID id,Session session){
        return db.queryForObject("""
            select enabled,to_char(guest_time,'HH24:MI'),generation,sid,exists(
                select from push_challenge where device_id=d.id and expires_at>now() and consumed_at is null)
            from push_device d where id=?
            """,(r,n)->new State(r.getBoolean(1),r.getString(2),r.getLong(3),
                session!=null && session.sid().equals(r.getObject(4)),r.getBoolean(5)),id);
    }
    record Keys(String p256dh,String auth){}
    record Subscription(String endpoint,Keys keys){}
    record Change(Boolean enabled,String guestTime,Long generation,Subscription subscription){}
    private byte[] decode(String key,int bytes){
        try{
            if(key==null||key.length()>100)throw invalid();
            var decoded=Base64.getUrlDecoder().decode(key);
            if(decoded.length!=bytes || (bytes==65 && decoded[0]!=4))throw invalid();
            return decoded;
        }catch(IllegalArgumentException e){throw invalid();}
    }
    private void lock(UUID id,Long generation,Session s){
        if(s!=null)sessions.lockCurrent(s);
        if(generation==null||generation<0)throw invalid();
        if(db.queryForList("select id from push_device where id=? and generation=? for update",id,generation).isEmpty())throw conflict();
    }
    private void cancel(UUID id){
        db.update("delete from push_challenge where device_id=?",id);
        db.update("update delivery set status='CANCELLED' where device_id=? and deadline>now()",id);
    }
    @Transactional
    public State save(UUID id,Session s,Change change){
        lock(id,change.generation(),s);
        if(change.enabled()==null)throw invalid();
        String time=change.guestTime();
        if(time!=null&&!time.matches("([01][0-9]|2[0-3]):[0-5][0-9]"))throw invalid();
        var old=state(id,s);
        if(change.enabled() && s==null && time==null && old.guestTime()==null)throw invalid();
        if(change.enabled()&&!supported)throw new Problem(503,"PUSH_DISABLED","Máy chủ chưa bật thông báo đẩy.");
        var sub=change.subscription();
        if(change.enabled() && sub!=null){
            if(!allowed(sub.endpoint())||sub.keys()==null)throw invalid();
            limit("endpoint:"+UUID.nameUUIDFromBytes(sub.endpoint().getBytes(StandardCharsets.UTF_8)),5);
            byte[] key=decode(sub.keys().p256dh(),65),secret=decode(sub.keys().auth(),16);
            if(!db.queryForList("select id from push_device where endpoint=? and id<>?",sub.endpoint(),id).isEmpty())throw conflict();
            db.update("delete from push_challenge where device_id=?",id);
            db.update("update push_device set generation=generation+1 where id=? and not enabled",id);
            db.update("""
                insert into push_challenge(device_id,generation,challenge_hash,endpoint,p256dh,auth,guest_time,sid)
                values (?,?,?,?,?,?,?::time,?)
                """,id,old.enabled()?old.generation():old.generation()+1,hash(token()),sub.endpoint(),key,secret,time,s==null?null:s.sid());
        }else{
            if(change.enabled()&&!old.enabled())throw invalid();
            cancel(id);
            db.update("""
                update push_device d set enabled=?,guest_time=coalesce(?::time,guest_time),sid=?,
                    awaiting_first_digest=d.awaiting_first_digest or d.sid is not null,
                    last_cutoff=case when d.sid is not null and ?::uuid is null then
                        least(now(),(select least(expires_at,revoked_at) from login_session where sid=d.sid))
                        else d.last_cutoff end,
                    generation=generation+1,changed_at=now() where id=?
                """,change.enabled(),time,s==null?null:s.sid(),s==null?null:s.sid(),id);
        }
        return state(id,s);
    }
    @Transactional
    public void confirm(UUID id,String challenge){
        db.queryForList("select id from push_device where id=? for update",id);
        int changed=db.update("""
            update push_device d set enabled=true,endpoint=c.endpoint,p256dh=c.p256dh,auth=c.auth,
              guest_time=coalesce(c.guest_time,d.guest_time),sid=c.sid,changed_at=now(),
              awaiting_first_digest=d.awaiting_first_digest or d.sid is not null,
              last_cutoff=case when d.sid is not null and c.sid is null then
                  least(now(),(select least(expires_at,revoked_at) from login_session where sid=d.sid))
                  else d.last_cutoff end
            from push_challenge c where d.id=? and d.id=c.device_id and c.generation=d.generation
              and c.challenge_hash=? and c.consumed_at is null and c.expires_at>clock_timestamp()
              and (c.sid is null or exists(select from login_session where sid=c.sid and revoked_at is null and expires_at>now()))
            """,id,hash(challenge));
        if(changed!=1)throw conflict();
        cancel(id);
        db.update("update push_device set generation=generation+1 where id=?",id);
    }
    @Transactional
    public void bind(UUID id,Long generation,Session s){
        lock(id,generation,s);
        if(state(id,s).bound())return;
        cancel(id);
        db.update("update push_device set sid=?,generation=generation+1,changed_at=now() where id=?",s.sid(),id);
    }
}
