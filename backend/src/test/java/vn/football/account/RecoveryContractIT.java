package vn.football.account;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class RecoveryContractIT extends AccountFixture {
    @Test void neutralAndSingleUse() throws Exception {
        var first=send("forgot-password",Map.of("email",email)).andExpect(status().isAccepted()).andReturn().getResponse();
        db().update("insert into user_account(email_key,password_hash,verified_at) values (?,'dummy',now())",email);
        db().update("delete from auth_limit");
        var next=send("forgot-password",Map.of("email",email)).andExpect(status().isAccepted()).andReturn().getResponse();
        assertEquals(first.getContentAsString(),next.getContentAsString());
        send("reset-password",Map.of("token","invalid","newPassword",password)).andExpect(status().isBadRequest());
        var service=app.getBean(ChallengeService.class);
        var firstCode=service.claim();
        service.finish(firstCode,true);
        db().update("update mail_challenge set expires_at=now()-interval '5 minutes'");
        send("reset-password",Map.of("token",firstCode.token(),"newPassword",password)).andExpect(status().isBadRequest());
        db().update("delete from auth_limit");
        send("forgot-password",Map.of("email",email)).andExpect(status().isAccepted());
        var current=service.claim();
        service.finish(current,true);
        var sessions=app.getBean(vn.football.security.SessionRepository.class);
        var existing=sessions.issue(current.account(),java.time.Instant.now());
        var body=Map.of("token",current.token(),"newPassword",password);
        send("reset-password",body).andExpect(status().isNoContent());
        send("reset-password",body).andExpect(status().isBadRequest());
        assertThrows(SecurityException.class,()->sessions.active(existing.accountId(),existing.sid(),java.time.Instant.now()));
        assertEquals(existing.accountId(),db().queryForObject("select id from user_account",UUID.class));
        login().andExpect(status().isOk());
    }
}
