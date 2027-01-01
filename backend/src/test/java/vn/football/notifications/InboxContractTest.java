package vn.football.notifications;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.football.security.*;
import java.util.UUID;
import java.time.Instant;
import jakarta.servlet.http.Cookie;
import tools.jackson.databind.json.JsonMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InboxContractTest extends WebFixture {
 @Test void mailbox() throws Exception {
    var db=app.getBean(JdbcTemplate.class);
    var id=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values('inbox@example.test','test',now()) returning id",UUID.class);
    var session=app.getBean(SessionRepository.class).issue(id,Instant.now());
    var cookie=new Cookie("football_demo",app.getBean(JwtService.class).issue(session));
    String root="/api/v1/notifications";
    mvc.perform(get(root).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.data.unreadCount").value(0));
    mvc.perform(get(root+"/preferences").cookie(cookie)).andExpect(jsonPath("$.data.items.length()").value(10));
    var csrf=mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
    var token=new JsonMapper().readTree(csrf.getContentAsString()).at("/data/token").asString();
    var other=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values('other@example.test','test',now()) returning id",UUID.class);
    var repo=app.getBean(SessionRepository.class);
    var b=repo.issue(other,Instant.now());
    var second=new Cookie("football_demo",app.getBean(JwtService.class).issue(b));
    db.update("insert into favorite_league(account_id,league_id) values(?,1)",id);
    db.update("insert into favorite_fixture(account_id,fixture_id) values(?,1)",id);
    var writer=new InboxWriter(db);
    for(int n=1;n<=25;n++) writer.publish(1,"demo","SCHEDULE",n,EventKind.SCORE,"score"+n,null,"{}");
    var result=mvc.perform(get(root).cookie(cookie)).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.items.length()").value(20)).andExpect(jsonPath("$.data.unreadCount").value(25))
        .andReturn().getResponse();
    var cursor=new JsonMapper().readTree(result.getContentAsString()).at("/data/nextCursor").asString();
    mvc.perform(get(root).param("before",cursor).cookie(cookie)).andExpect(jsonPath("$.data.items.length()").value(5));
    mvc.perform(get(root).param("before",cursor).cookie(second)).andExpect(status().isBadRequest());
    for(int n=0;n<10;n++) {
        mvc.perform(get(root).cookie(cookie)).andExpect(jsonPath("$.data.unreadCount").value(25));
        mvc.perform(get(root)).andExpect(status().isUnauthorized());
        mvc.perform(get(root).cookie(second)).andExpect(jsonPath("$.data.items").isEmpty());
    }
    for(var user:java.util.List.of(b,session,session)){
        mvc.perform(put(root+"/"+cursor+"/read").cookie(user==b?second:cookie,csrf.getCookie("XSRF-TOKEN"))
            .header("Origin",origin()).header("X-XSRF-TOKEN",token).header("X-Session-View",user.viewId()))
            .andExpect(status().is(user==b?404:204));
    }
    mvc.perform(get(root).cookie(cookie)).andExpect(jsonPath("$.data.unreadCount").value(24));
    mvc.perform(put(root+"/"+cursor+"/read").cookie(cookie).header("Origin",origin())
        .header("X-Session-View",session.viewId())).andExpect(status().isForbidden());
    mvc.perform(put(root+"/"+cursor+"/read").cookie(cookie,csrf.getCookie("XSRF-TOKEN"))
        .header("Origin",origin()).header("X-XSRF-TOKEN",token).header("X-Session-View",b.viewId()))
        .andExpect(status().isConflict());
    writer.publish(1,"demo","SCHEDULE",26,EventKind.SCORE,"between",null,"{}");
    String op=UUID.randomUUID().toString();
    for(int i=0;i<2;i++){
        mvc.perform(put(root+"/preferences/SCORE").cookie(cookie,csrf.getCookie("XSRF-TOKEN")).header("Origin",origin())
            .header("X-XSRF-TOKEN",token).header("X-Session-View",session.viewId()).contentType("application/json")
            .content("{\"enabled\":false,\"version\":0}")).andExpect(status().is(i==0?204:409));
        if(i==1) {
            writer.publish(1,"demo","SCHEDULE",26,EventKind.SCORE,"disabled",null,"{}");
            writer.publish(1,"demo","SCHEDULE",27,EventKind.FINISHED,"finished",null,"{}");
        }
        mvc.perform(put(root+"/read-all").cookie(cookie,csrf.getCookie("XSRF-TOKEN")).header("Origin",origin())
            .header("X-XSRF-TOKEN",token).header("X-Session-View",session.viewId()).contentType("application/json")
            .content("{\"operationId\":\""+op+"\"}")).andExpect(status().isNoContent());
    }
    mvc.perform(get(root).cookie(cookie)).andExpect(jsonPath("$.data.unreadCount").value(1))
        .andExpect(jsonPath("$.data.items[0].kind").value("FINISHED"));
    db.update("update inbox_item set created_at=now()-interval '720 hours',expires_at=now() where read_at is null");
    mvc.perform(get(root).cookie(cookie)).andExpect(jsonPath("$.data.unreadCount").value(0));
    app.getBean(RetentionJob.class).cleanInbox();
    org.junit.jupiter.api.Assertions.assertEquals(26,db.queryForObject("select count(*) from inbox_item",Integer.class));
    // Concurrent retries must commit exactly one cutoff even if a writer races both.
    var operation=UUID.randomUUID();
    var inbox=app.getBean(InboxRepository.class);
    var start=new java.util.concurrent.CyclicBarrier(3);
    try(var pool=java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
        var reads=new java.util.ArrayList<java.util.concurrent.Future<?>>();
        for(int n=0;n<2;n++)reads.add(pool.submit(()->{
            start.await(10,java.util.concurrent.TimeUnit.SECONDS);
            inbox.readAll(session,operation);
            return null;
        }));
        start.await(10,java.util.concurrent.TimeUnit.SECONDS);
        writer.publish(1,"demo","SCHEDULE",28,EventKind.START,"start",null,"{}");
        for(var task:reads)task.get(10,java.util.concurrent.TimeUnit.SECONDS);
    }
    org.junit.jupiter.api.Assertions.assertTrue(db.queryForObject("""
        select (i.seq<=o.through_seq)=(i.read_at is not null)
        from inbox_item i join read_operation o on o.operation_id=?
        where i.account_id=? order by i.seq desc limit 1
        """,Boolean.class,operation,id));
 }
}
