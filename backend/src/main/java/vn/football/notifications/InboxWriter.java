package vn.football.notifications;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

// Runs on the caller's publication transaction. The account lock also fences read-all.
public record InboxWriter(JdbcTemplate db) {
    public void publish(long fixture,String provider,String scope,long revision,EventKind kind,String key,
                        String before,String after) {
        publish(fixture,provider,scope,revision,kind,key,before,after,null);
    }

    void publish(long fixture,String provider,String scope,long revision,EventKind kind,String key,
                 String before,String after,java.time.Instant reminderDue) {
        var due=reminderDue==null?null:java.sql.Timestamp.from(reminderDue);
        long start=System.nanoTime();
        var events=db.queryForList("""
            insert into football_event(fixture_id,provider,scope,revision,kind,event_key,confirmed_at,context,before_state,after_state)
            select f.id,?,?,?,?,?,clock_timestamp(),
              jsonb_build_object('home',h.name,'away',a.name,'league',l.name,'season',s.label,'round',f.round,
                'stage',st.name,'simulated',?='demo'),?::jsonb,?::jsonb
            from fixture f join season s on s.id=f.season_id join league l on l.id=s.league_id
            join team h on h.id=f.home_id join team a on a.id=f.away_id join stage st on st.id=f.stage_id
            where f.id=? on conflict do nothing returning id
            """,UUID.class,provider,scope,revision,kind.name(),key,provider,before,after,fixture);
        if(events.isEmpty()){NotificationMetrics.duplicate();return;}
        // Queue only rows inserted by this publication.
        db.update("""
            with target as (select f.*,s.league_id from fixture f join season s on s.id=f.season_id where f.id=?),
            recipients as (
                select account_id from favorite_fixture join target t on t.id=fixture_id
                union select account_id from favorite_team join target t on team_id in (t.home_id,t.away_id)
                union select account_id from favorite_league l join target t on l.league_id=t.league_id
            ), numbered as (
                insert into account_inbox(account_id,last_seq)
                select r.account_id,1 from recipients r where not exists(
                    select from event_preference p where p.account_id=r.account_id and p.kind=? and not p.enabled)
                order by r.account_id on conflict(account_id) do update set last_seq=account_inbox.last_seq+1
                returning account_id,last_seq
            ), inserted as (
                insert into inbox_item(account_id,event_id,seq)
                select account_id,?,last_seq from numbered returning id,account_id,event_id
            )
            insert into delivery(device_id,generation,event_id,inbox_id,due_at,deadline)
            select d.id,d.generation,i.event_id,i.id,coalesce(?::timestamptz,e.confirmed_at),
                coalesce(?::timestamptz,e.confirmed_at)+interval '60 seconds'
            from inserted i join football_event e on i.event_id=e.id
            join login_session s on s.account_id=i.account_id and s.revoked_at is null and s.expires_at>clock_timestamp()
            join push_device d on d.sid=s.sid and d.enabled
            on conflict do nothing
            """,fixture,kind.name(),events.getFirst(),due,due);
        NotificationMetrics.inbox(start);
    }
}
