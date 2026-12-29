package vn.football.account;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

abstract class AccountFixture extends vn.football.security.WebFixture {
    String email = "a@example.test", password = "a long sample password";
    JdbcTemplate db() { return app.getBean(JdbcTemplate.class); }
    ResultActions send(String route, Map<String,String> data, jakarta.servlet.http.Cookie... cookies) throws Exception {
        var csrf = mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
        var json = new JsonMapper();
        var req = post("/api/v1/auth/"+route).cookie(csrf.getCookie("XSRF-TOKEN"))
            .header("X-XSRF-TOKEN",json.readTree(csrf.getContentAsString()).at("/data/token").asText())
            .header("Origin","http://localhost:3000").contentType("application/json").content(json.writeValueAsString(data));
        if (cookies.length>0) req.cookie(cookies);
        return mvc.perform(req);
    }
    ResultActions register() throws Exception { return send("register",Map.of("email",email)); }
    ResultActions login() throws Exception { return send("login",Map.of("email",email,"password",password)); }
}
