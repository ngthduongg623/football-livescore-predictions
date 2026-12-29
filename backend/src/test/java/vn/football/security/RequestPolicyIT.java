package vn.football.security;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import tools.jackson.databind.json.JsonMapper;

class RequestPolicyIT extends WebFixture {
    @Test void privatePolicy() throws Exception {
        var response = mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk())
            .andExpect(header().string("Cache-Control","private, no-store")).andReturn().getResponse();
        var token = new JsonMapper().readTree(response.getContentAsString()).at("/data/token").asText();
        var cookie = response.getCookie("XSRF-TOKEN");
        for (var method : new org.springframework.http.HttpMethod[]{org.springframework.http.HttpMethod.POST,
                org.springframework.http.HttpMethod.PUT,org.springframework.http.HttpMethod.DELETE}) {
            String path = method.name().equals("POST") ? "/api/v1/auth/logout" : "/api/v1/favorites/teams/1";
            mvc.perform(request(method,path).header("Origin","http://localhost:3000"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("REQUEST_REJECTED"));
            mvc.perform(request(method,path).cookie(cookie).header("X-XSRF-TOKEN",token).header("Origin","https://other.invalid"))
                .andExpect(status().isForbidden());
            mvc.perform(request(method,path).cookie(cookie).header("X-XSRF-TOKEN",token).header("Origin","http://localhost:3000"))
                .andExpect(status().isUnauthorized()).andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.error.code").value("SESSION_REQUIRED"));
        }
    }

    @Test void staleViewCannotLogoutNewSession() throws Exception {
        var db = app.getBean(org.springframework.jdbc.core.JdbcTemplate.class);
        var id = db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values('view@example.test','hash',now()) returning id",java.util.UUID.class);
        var repo = app.getBean(SessionRepository.class);
        var session = repo.issue(id, java.time.Instant.now());
        var jwt = app.getBean(JwtService.class).issue(session);
        var cookie = new jakarta.servlet.http.Cookie("football_demo",jwt);
        mvc.perform(get("/api/v1/favorites").header("Authorization","Bearer "+jwt))
            .andExpect(status().isUnauthorized());
        var csrf = mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
        var token = new JsonMapper().readTree(csrf.getContentAsString()).at("/data/token").asText();
        mvc.perform(post("/api/v1/auth/logout").cookie(cookie,csrf.getCookie("XSRF-TOKEN"))
            .header("Origin","http://localhost:3000").header("X-XSRF-TOKEN",token)
            .header("X-Session-View","stale")).andExpect(status().isConflict());
        repo.revokeAll(id,java.time.Instant.now());
        mvc.perform(get("/api/v1/favorites").cookie(cookie)).andExpect(status().isUnauthorized());
    }
}
