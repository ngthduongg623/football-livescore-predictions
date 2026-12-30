package vn.football.account;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;
import vn.football.security.*;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ResetRaceIT extends AccountFixture {
    private static jakarta.servlet.http.Cookie[] sessionCookies(org.springframework.mock.web.MockHttpServletResponse login) {
        // The login response also expires the old CSRF cookie. Browsers discard it.
        return Arrays.stream(login.getCookies()).filter(c->c.getMaxAge()!=0 && c.getName().startsWith("football_demo_"))
            .toArray(jakarta.servlet.http.Cookie[]::new);
    }
    @Test void expiredVerificationCannotSetPassword() throws Exception {
        String pending="expired@example.test";
        var service=app.getBean(ChallengeService.class);
        app.getBean(AccountRepository.class).enqueue(pending,"VERIFY",true);
        var code=service.claim();
        service.finish(code,true);
        db().update("update mail_challenge set expires_at=now()-interval '1 second' where account_id=?",code.account());
        send("verify",Map.of("token",code.token(),"password",password)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.code").value("INVALID_LINK"));
        send("login",Map.of("email",pending,"password",password)).andExpect(status().isUnauthorized());
        assertTrue(db().queryForObject("select verified_at is null and password_hash is null from user_account where id=?",
            Boolean.class,code.account()));
    }

    @Test void resetWinsOverWaitingOperations() throws Exception {
        var accounts=app.getBean(AccountRepository.class);
        var challenges=app.getBean(ChallengeService.class);
        accounts.enqueue(email,"VERIFY",true);
        var verify=challenges.claim();
        challenges.finish(verify,true);
        send("verify",Map.of("token",verify.token(),"password",password)).andExpect(status().isNoContent());
        var one=login().andReturn().getResponse();
        var two=login().andReturn().getResponse();
        var json=new JsonMapper();
        var csrf=mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
        var remove=delete("/api/v1/favorites/teams/1")
            .cookie(sessionCookies(one)).cookie(csrf.getCookie("XSRF-TOKEN"))
            .header("X-XSRF-TOKEN",json.readTree(csrf.getContentAsString()).at("/data/token").asText())
            .header("Origin","http://localhost:3000")
            .header("X-Session-View",json.readTree(one.getContentAsString()).at("/data/viewId").asText());
        db().update("insert into favorite_team(account_id,team_id) values (?,1)",verify.account());
        db().update("insert into favorite_fixture(account_id,fixture_id) values (?,1)",verify.account());
        accounts.enqueue(email,"RESET",false);
        var code=challenges.claim();
        challenges.finish(code,true);
        accounts.enqueue(email,"RESET",false);
        var delayed=challenges.claim();
        String next=UUID.randomUUID().toString();
        var body=Map.of("token",code.token(),"newPassword",next);
        try(var pool=Executors.newFixedThreadPool(4)) {
            var pending=app.getBean(TransactionTemplate.class).execute(tx->{
                app.getBean(RecoveryService.class).complete(code.token(),next);
                var stale=pool.submit(()->login().andReturn().getResponse().getStatus());
                var repeated=pool.submit(()->send("reset-password",body).andReturn().getResponse().getStatus());
                var change=pool.submit(()->mvc.perform(remove).andReturn().getResponse().getStatus());
                var late=pool.submit(()->{ challenges.finish(delayed,true); return 0; });
                org.awaitility.Awaitility.await().until(()->db().queryForObject(
                    "select count(*) from pg_stat_activity where wait_event_type='Lock' and query like '%user_account%'",Integer.class)>=4);
                return List.of(stale,repeated,change,late);
            });
            for(int i=0;i<4;i++) assertEquals(List.of(401,400,401,0).get(i),pending.get(i).get());
        }
        for(var response:List.of(one,two))
            mvc.perform(get("/api/v1/favorites").cookie(sessionCookies(response))).andExpect(status().isUnauthorized());
        assertFalse(challenges.stillLeased(delayed));
        assertEquals(0,db().queryForObject("select count(*) from mail_challenge where account_id=? and state in ('ACTIVE','PENDING')",
            Integer.class,verify.account()));
        password=next;
        var fresh=login().andExpect(status().isOk()).andReturn().getResponse();
        mvc.perform(get("/api/v1/favorites").cookie(sessionCookies(fresh)))
            .andExpect(jsonPath("$.data.teams[0].id").value("1")).andExpect(jsonPath("$.data.matches[0].id").value("1"));
    }
}
