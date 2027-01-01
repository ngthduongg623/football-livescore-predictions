package vn.football.notifications;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static vn.football.notifications.EventKind.*;

public record EventDiff(JdbcTemplate db) {
    private static final JsonMapper JSON=new JsonMapper();
    private static final Set<String> LIVE=Set.of("FIRST_HALF","HALF_TIME","SECOND_HALF","EXTRA_TIME","PENALTIES");
    static List<EventKind> compare(JsonNode old,JsonNode next) {
        List<EventKind> out=new ArrayList<>();
        String from=old.path("status").asString(), to=next.path("status").asString();
        if(!from.equals(to)) {
            if(LIVE.contains(to) && Set.of("SCHEDULED","POSTPONED").contains(from))out.add(START);
            if(to.equals("FINISHED"))out.add(FINISHED);
            if(to.equals("POSTPONED"))out.add(POSTPONED);
            if(to.equals("CANCELLED"))out.add(CANCELLED);
        }
        if(to.equals("SCHEDULED") && !old.path("kickoff").equals(next.path("kickoff")))out.add(RESCHEDULED);
        if(next.hasNonNull("home") && (!old.path("home").equals(next.path("home")) ||
            !old.path("away").equals(next.path("away")))) {
            int h=next.path("home").asInt(),a=next.path("away").asInt();
            if(old.hasNonNull("home") || h+a>0)
                out.add(old.hasNonNull("home") && (h<old.path("home").asInt() || a<old.path("away").asInt()) ? CORRECTION:SCORE);
        }
        return out;
    }

    public void capture(String provider,String scope,long run) {
        boolean details=scope.startsWith("details:");
        if(!details && !scope.startsWith("fixtures:"))return;
        if(!provider.equals("demo") && !provider.equals("highlightly"))return;
        if(!scope.matches("(fixtures|details):[0-9]+"))return;
        String batch="demo";
        if(!provider.equals("demo")) {
            var active=db.queryForList("""
                select r.batch_id::text from import_run r join provider_batch b using(batch_id)
                where r.id=? and b.status='ACTIVE' and b.provider=? and current_schema()='public'
                """,String.class,run,provider);
            if(active.isEmpty())return;
            batch=active.getFirst();
        }
        String area=details?"DETAIL":"SCHEDULE";
        long target=Long.parseLong(scope.split(":")[1]);
        String snapshot=details ? """
            (select coalesce(jsonb_object_agg(k,qty),'{}') from (
              select kind || ':' || case when event_key like 'id:%' then event_key else
                jsonb_build_array(period,minute,added_minute,team_id,player_id)::text end k,count(*) qty
              from match_event where fixture_id=f.id and kind in ('RED_CARD','PENALTY_AWARDED') and not revoked group by 1
            ) cards)
            """ : """
            jsonb_build_object('status',f.status,'home',f.home_goals,'away',f.away_goals,
              'kickoff',coalesce(f.kickoff_at::text,f.scheduled_date::text))
            """;
        var rows=db.queryForList("""
            select f.id,b.snapshot::text prev,jsonb_build_object('batch',?::text,'state',%s)::text current_state
            from fixture f left join fixture_baseline b on b.fixture_id=f.id and b.provider=? and b.scope=?
            where %s order by f.id
            """.formatted(snapshot,details?"f.id=?":"f.season_id=? and f.schedule_import=?"),
            details?new Object[]{batch,provider,area,target}:new Object[]{batch,provider,area,target,run});
        var writer=new InboxWriter(db);
        for(var row:rows) {
            long id=(Long)row.get("id");
            String previous=(String)row.get("prev"), current=(String)row.get("current_state");
            if(current.equals(previous))continue;
            db.update("""
                insert into fixture_baseline(provider,fixture_id,scope,revision,confirmed_at,snapshot)
                values (?,?,?,?,clock_timestamp(),?::jsonb) on conflict(provider,fixture_id,scope)
                do update set snapshot=excluded.snapshot,revision=excluded.revision,confirmed_at=excluded.confirmed_at
                """,provider,id,area,run,current);
            if(previous==null || !batch.equals(JSON.readTree(previous).path("batch").asString()))continue;
            var old=JSON.readTree(previous).path("state");
            var next=JSON.readTree(current).path("state");
            if(!details) {
                // A confirmed start establishes a clean boundary for the first live
                // timeline. Initial imports of games already in progress remain silent.
                if ("SCHEDULED".equals(old.path("status").asString()) && LIVE.contains(next.path("status").asString()))
                    db.update("""
                        insert into fixture_baseline(provider,fixture_id,scope,revision,confirmed_at,snapshot)
                        values (?,?,'DETAIL',?,clock_timestamp(),jsonb_build_object('batch',?::text,'state','{}'::jsonb))
                        on conflict(provider,fixture_id,scope) do update set snapshot=excluded.snapshot,
                            revision=excluded.revision,confirmed_at=excluded.confirmed_at
                        where fixture_baseline.snapshot->>'batch' is distinct from excluded.snapshot->>'batch'
                        """,provider,id,run,batch);
                for(var kind:compare(old,next))
                    writer.publish(id,provider,area,run,kind,run+":"+kind,old.toString(),next.toString());
            } else {
                var keys=new TreeSet<>(old.propertyNames());
                keys.addAll(next.propertyNames());
                for(String key:keys) {
                    int delta=next.path(key).asInt(0)-old.path(key).asInt(0);
                    for(int i=0;i<Math.abs(delta);i++)
                        writer.publish(id,provider,area,run,delta>0?EventKind.valueOf(key.split(":")[0]):CORRECTION,run+":"+key+":"+i,old.toString(),next.toString());
                }
            }
        }
    }
}
