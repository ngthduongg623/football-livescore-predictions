package vn.football.account;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import tools.jackson.databind.json.JsonMapper;

class LoginContractIT extends AccountFixture {
    @Test void lifecycle() throws Exception {
        login().andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
        db().update("insert into user_account(email_key,password_hash,verified_at) values (?,?,now())", email,
            Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8().encode(password));
        var response=login().andExpect(status().isOk()).andExpect(jsonPath("$.data.viewId").exists()).andReturn().getResponse();
        var pointer=response.getCookie("football_demo_view");
        assertTrue(pointer.isHttpOnly());
        var cookie=response.getCookie("football_demo_"+pointer.getValue());
        assertTrue(cookie.isHttpOnly());
        assertEquals("/api/v1",cookie.getPath());
        assertFalse(response.getContentAsString().contains(cookie.getValue()));
        mvc.perform(get("/api/v1/auth/session").cookie(pointer,cookie)).andExpect(status().isOk());
        send("logout",Map.of(),pointer,cookie).andExpect(status().isConflict());
        var json=new JsonMapper();
        var csrf=mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
        mvc.perform(post("/api/v1/auth/logout").cookie(pointer,cookie,csrf.getCookie("XSRF-TOKEN"))
            .header("Origin","http://localhost:3000")
            .header("X-Session-View",json.readTree(response.getContentAsString()).at("/data/viewId").asText())
            .header("X-XSRF-TOKEN",json.readTree(csrf.getContentAsString()).at("/data/token").asText()))
            .andExpect(status().isNoContent())
            .andExpect(cookie().maxAge(cookie.getName(),0))
            .andExpect(cookie().doesNotExist(pointer.getName()));
        mvc.perform(get("/api/v1/auth/session").cookie(pointer,cookie)).andExpect(status().isUnauthorized());
    }
}
