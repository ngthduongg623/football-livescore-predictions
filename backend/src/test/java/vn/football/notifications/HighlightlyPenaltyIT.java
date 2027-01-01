package vn.football.notifications;

import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ObjectNode;
import vn.football.matches.HighlightlyFixture;
import vn.football.matches.MatchDetailImporter;
import static org.junit.jupiter.api.Assertions.*;

class HighlightlyPenaltyIT extends HighlightlyFixture {
    @Test void penaltyContract(){
        importer.refresh(config,first);
        long fixture=id("select id from fixture where external_id=1325438390");
        var service=new MatchDetailImporter.Highlightly(input);
        var body=(ObjectNode)matches.get("33973/2026").getFirst().deepCopy();
        var event=(ObjectNode)body.path("events").get(0);
        api.respond("matches/1325438390",json.createArrayNode().add(body));
        api.respond("statistics/1325438390",body.path("statistics"));
        for(boolean enabled:List.of(true,false)){
            var owner=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values(?,'test',now()) returning id",UUID.class,"var"+enabled+"@test.org");
            db.update("insert into favorite_fixture(account_id,fixture_id) values(?,?)",owner,fixture);
            var sid=db.queryForObject("insert into login_session(account_id,issued_at,expires_at) values(?,now(),now()+interval '30 minutes') returning sid",UUID.class,owner);
            db.update("""
                insert into push_device(device_token_hash,endpoint,p256dh,auth,enabled,sid)
                values(?,?,?,?,true,?)
                """,DeviceService.hash(DeviceService.token()),"https://example.invalid/"+enabled,new byte[65],new byte[16],sid);
            for(String kind:List.of("PENALTY_AWARDED","CORRECTION"))
                db.update("insert into event_preference(account_id,kind,enabled) values(?,?,?)",owner,kind,enabled);
        }
        int step=0;
        var received=new java.util.concurrent.ConcurrentLinkedQueue<String>();
        for(String type:List.of("Penalty","Missed Penalty","VAR Penalty","VAR Penalty","VAR Penalty Cancelled")){
            event.put("type",type);
            service.refresh(fixture,first.plusSeconds(++step));
            assertEquals(switch(type){
                case "Penalty" -> "GOAL";
                case "Missed Penalty" -> "MISSED_PENALTY";
                default -> "PENALTY_AWARDED";
            },db.queryForObject("select kind from match_event where fixture_id=?",String.class,fixture));
            assertEquals(type.endsWith("Cancelled"),db.queryForObject("select revoked from match_event where fixture_id=?",Boolean.class,fixture));
            PushWorker.dispatch(new DeliveryRepository(db),(job,row)->{
                received.add(row.get("endpoint").toString());
                return new PushWorker.Result(201,0);
            });
            assertEquals(step<3?0:step<5?1:2,received.size());
        }
        assertEquals(List.of("https://example.invalid/true","https://example.invalid/true"),List.copyOf(received));
        assertEquals(List.of("vartrue@test.org PENALTY_AWARDED","vartrue@test.org CORRECTION"),db.queryForList("""
            select u.email_key||' '||e.kind from inbox_item i join user_account u on i.account_id=u.id
            join football_event e on e.id=i.event_id order by i.seq
            """,String.class));
    }
}
