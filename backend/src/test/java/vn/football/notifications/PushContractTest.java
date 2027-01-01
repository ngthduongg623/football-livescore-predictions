package vn.football.notifications;

import java.util.*;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;
import vn.football.security.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class PushContractTest extends WebFixture {
    static final String ROOT="/api/v1/push/", DEVICE=ROOT+"device";
    MockHttpServletRequestBuilder write(MockHttpServletRequestBuilder req,Cookie cookie,String body) throws Exception {
        var csrf=mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
        var token=new JsonMapper().readTree(csrf.getContentAsString()).at("/data/token").asString();
        return req.cookie(cookie,csrf.getCookie("XSRF-TOKEN")).header("Origin",origin())
            .header("X-XSRF-TOKEN",token).contentType("application/json").content(body);
    }
    @Test void device() throws Exception {
        var db=app.getBean(JdbcTemplate.class);
        mvc.perform(get(ROOT+"config")).andExpect(status().isOk()).andExpect(jsonPath("$.data.supported").value(false));
        var cookie=mvc.perform(get(DEVICE)).andExpect(jsonPath("$.data.enabled").value(false))
            .andReturn().getResponse().getCookie("push_demo");
        assertTrue(cookie.isHttpOnly());
        var other=mvc.perform(get(DEVICE)).andReturn().getResponse().getCookie("push_demo");
        String save="""
            {"enabled":false,"guestTime":"08:15","generation":0}
            """;
        mvc.perform(put(DEVICE).cookie(cookie).header("Origin",origin())).andExpect(status().isForbidden());
        mvc.perform(write(put(DEVICE),cookie,save)).andExpect(jsonPath("$.data.guestTime").value("08:15"));
        mvc.perform(write(put(DEVICE),cookie,save)).andExpect(status().isConflict());
        mvc.perform(get(ROOT+"deliveries/"+UUID.randomUUID()).cookie(other)).andExpect(status().isNotFound());
        String proof=DeviceService.token();
        String confirm=new JsonMapper().writeValueAsString(Map.of("challenge",proof));
        db.update("""
            insert into push_challenge(device_id,generation,challenge_hash,endpoint,p256dh,auth)
            select id,generation,?,'https://fcm.googleapis.com/test',?,? from push_device where generation=1
            """,DeviceService.hash(proof),new byte[65],new byte[16]);
        mvc.perform(write(post(DEVICE+"/confirm"),other,confirm)).andExpect(status().isConflict());
        mvc.perform(write(post(DEVICE+"/confirm"),cookie,confirm)).andExpect(status().isNoContent());
        mvc.perform(write(post(DEVICE+"/confirm"),cookie,confirm)).andExpect(status().isConflict());
        mvc.perform(get(DEVICE).cookie(cookie)).andExpect(jsonPath("$.data.enabled").value(true))
            .andExpect(jsonPath("$.data.endpoint").doesNotExist());
        mvc.perform(write(post(DEVICE+"/bind"),cookie,"{}")).andExpect(status().isUnauthorized());
        db.update("""
            insert into push_challenge(device_id,generation,challenge_hash,created_at,expires_at)
            select id,generation,?,now()-interval '61 seconds',now()-interval '1 second'
            from push_device where generation=2
            """,DeviceService.hash(proof));
        mvc.perform(write(post(DEVICE+"/confirm"),cookie,confirm)).andExpect(status().isConflict());
        var owner=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values('binding@example.test','test',now()) returning id",UUID.class);
        var sessions=app.getBean(SessionRepository.class);
        var session=sessions.issue(owner,java.time.Instant.now());
        var jwt=new Cookie("football_demo",app.getBean(JwtService.class).issue(session));
        mvc.perform(write(post(DEVICE+"/bind"),cookie,"{\"generation\":2}").cookie(jwt)
            .header("X-Session-View",session.viewId())).andExpect(status().isNoContent());
        db.update("insert into favorite_fixture(account_id,fixture_id) values(?,1)",owner);
        new InboxWriter(db).publish(1,"demo","SCHEDULE",101,EventKind.START,"start",null,"{}");
        var job=app.getBean(DeliveryRepository.class).claim(1).getFirst();
        String path=ROOT+"deliveries/"+job.id();
        mvc.perform(get(path).cookie(cookie,jwt)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.personal").value(true)).andExpect(jsonPath("$.data.tag").value(job.id().toString()));
        mvc.perform(get(path).cookie(other,jwt)).andExpect(status().isNotFound());
        sessions.revokeAll(owner,java.time.Instant.now());
        mvc.perform(get(path).cookie(cookie)).andExpect(status().isNotFound());
        for(String invalid:List.of("http://fcm.googleapis.com/a","https://127.0.0.1/a","https://fcm.googleapis.com.evil.test/a",
            "https://user@fcm.googleapis.com/x","https://fcm.googleapis.com:8080/a"))
            assertFalse(DeviceService.allowed(invalid));
    }
}
