package vn.football.favorites;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import java.time.Instant;
import jakarta.servlet.http.Cookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import tools.jackson.databind.json.JsonMapper;
import vn.football.security.*;

abstract class FavoriteFixture extends WebFixture {
    static final String ROOT="/api/v1/favorites";
    static final String DAY="/matches?date=2026-12-28&tz=Asia/Ho_Chi_Minh";
    JdbcTemplate db;
    SessionRepository.Session a,b;
    @org.junit.jupiter.api.BeforeEach void prepare() {
        db=app.getBean(JdbcTemplate.class);
        var id=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values (?,'hash',now()) returning id",
            UUID.class,UUID.randomUUID()+"@example.test");
        var repo=app.getBean(SessionRepository.class);
        a=repo.issue(id,Instant.now());
        b=repo.issue(id,Instant.now());
    }
    Cookie cookie(SessionRepository.Session session) {
        return new Cookie("football_demo",app.getBean(JwtService.class).issue(session));
    }
    ResultActions read(String path) throws Exception {
        return mvc.perform(get(ROOT+path).cookie(cookie(b)));
    }
    ResultActions write(SessionRepository.Session s,String method,String path) throws Exception {
        var csrf=mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
        String token=new JsonMapper().readTree(csrf.getContentAsString()).at("/data/token").asText();
        return mvc.perform(request(HttpMethod.valueOf(method),ROOT+"/"+path)
            .cookie(cookie(s),csrf.getCookie("XSRF-TOKEN")).header("X-XSRF-TOKEN",token)
            .header("X-Session-View",s.viewId()).header("Origin","http://localhost:3000"));
    }
    void save(String path) throws Exception {write(a,"PUT",path).andExpect(status().isNoContent());}
    void remove(String path) throws Exception {write(b,"DELETE",path).andExpect(status().isNoContent());}
}
