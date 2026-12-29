package vn.football.security;

import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import vn.football.security.SessionRepository.Session;

class SessionIsolationIT extends WebFixture {
    private Cookie cookie(Session s) {
        return new Cookie("football_demo",app.getBean(JwtService.class).issue(s));
    }
    private ResultActions write(Session s,String method,UUID view) throws Exception {
        var csrf=mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
        String path=method.equals("POST")?"auth/logout":"favorites/teams/1";
        return mvc.perform(request(HttpMethod.valueOf(method),"/api/v1/"+path)
            .cookie(cookie(s),csrf.getCookie("XSRF-TOKEN"))
            .header("X-XSRF-TOKEN",new JsonMapper().readTree(csrf.getContentAsString()).at("/data/token").asText())
            .header("Origin","http://localhost:3000").header("X-Session-View",view));
    }
    @Test void sessionOwnerAndRevocation() throws Exception {
        var db=app.getBean(JdbcTemplate.class);
        var repo=app.getBean(SessionRepository.class);
        var ids=db.queryForList("""
            insert into user_account(email_key,password_hash,verified_at)
            values ('a@example.test','hash',now()),('b@example.test','hash',now()) returning id
            """,UUID.class);
        var a=repo.issue(ids.getFirst(),Instant.now());
        var b=repo.issue(ids.getLast(),Instant.now());
        var expired=repo.issue(a.accountId(),Instant.now().minusSeconds(1801));
        for(String method:new String[]{"PUT","DELETE","POST"}) {
            write(expired,method,expired.viewId()).andExpect(status().isUnauthorized());
            write(b,method,a.viewId()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("SESSION_CHANGED"));
        }
        write(a,"PUT",a.viewId()).andExpect(status().isNoContent());
        write(b,"DELETE",b.viewId()).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/favorites").cookie(cookie(b))).andExpect(jsonPath("$.data.teams").isEmpty());
        mvc.perform(get("/api/v1/favorites").cookie(cookie(a))).andExpect(jsonPath("$.data.teams.length()").value(1));
        try(var pool=Executors.newSingleThreadExecutor()) {
            var pending=app.getBean(TransactionTemplate.class).execute(tx->{
                repo.revokeAll(a.accountId(),Instant.now());
                var waiting=pool.submit(()->write(a,"DELETE",a.viewId()));
                org.awaitility.Awaitility.await().until(()->db.queryForObject(
                    "select exists(select from pg_stat_activity where wait_event_type='Lock' and query like '%user_account%')",Boolean.class));
                return waiting;
            });
            pending.get().andExpect(status().isUnauthorized());
        }
        assertEquals(1,db.queryForObject("select count(*) from favorite_team",Integer.class));
    }
}
