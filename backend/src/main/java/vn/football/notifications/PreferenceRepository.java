package vn.football.notifications;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.core.env.Environment;

@Repository
public class PreferenceRepository {
    private final JdbcTemplate db;
    private final EventKind.Source source;
    public PreferenceRepository(JdbcTemplate db,Environment env) {
        this.db=db;
        source=env.matchesProfiles("demo")?EventKind.Source.DEMO:
            env.matchesProfiles("free")?EventKind.Source.FREE:EventKind.Source.REAL;
    }

    record Choice(EventKind kind,String label,boolean enabled,long version,EventKind.Coverage coverage){}
    List<Choice> list(UUID owner) {
        var choices=new EnumMap<EventKind,Choice>(EventKind.class);
        for(var k:EventKind.values())choices.put(k,new Choice(k,k.label(),true,0,k.coverage(source)));
        db.query("select kind,enabled,version from event_preference where account_id=?",rs->{
            var k=EventKind.valueOf(rs.getString(1));
            choices.put(k,new Choice(k,k.label(),rs.getBoolean(2),rs.getLong(3),k.coverage(source)));
        },owner);
        return List.copyOf(choices.values());
    }

    @org.springframework.transaction.annotation.Transactional
    public boolean save(UUID owner,EventKind kind,boolean enabled,long version) {
        int changed=version==0 ? db.update("""
            insert into event_preference(account_id,kind,enabled,version) values (?,?,?,1)
            on conflict do nothing
            """,owner,kind.name(),enabled) : db.update("""
            update event_preference set enabled=?,version=version+1,updated_at=clock_timestamp()
            where account_id=? and kind=? and version=?
            """,enabled,owner,kind.name(),version);
        if(changed==1 && !enabled){
            db.update("""
                update delivery l set status='CANCELLED'
                from inbox_item i join football_event e on e.id=i.event_id
                where l.inbox_id=i.id and i.account_id=? and e.kind=?
                  and l.status in ('PENDING','SENDING','ACCEPTED') and l.deadline>now()
                """,owner,kind.name());
        }
        return changed==1;
    }
}
