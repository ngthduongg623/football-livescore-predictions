package vn.football.account;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class RegistrationContractIT extends AccountFixture {
    @Test void duplicateVerifiedRegistrationReachesRepositoryWithoutChangingOwner() throws Exception {
        String address="verified@example.test";
        var owner=db().queryForObject("""
            insert into user_account(email_key,password_hash,verified_at)
            values(?, 'unchanged', now()) returning id
            """,UUID.class,address);
        var response=send("register",Map.of("email",address))
            .andExpect(status().isAccepted()).andExpect(cookie().doesNotExist("football_demo_view"))
            .andReturn().getResponse();
        assertTrue(response.getHeaders("Set-Cookie").stream().noneMatch(s->s.startsWith("football_demo")));
        assertEquals(1,db().queryForObject("select count from auth_limit where scope='mail' and key_hash=?",
            Integer.class,AccountRepository.digest(address)));
        assertEquals(owner,db().queryForObject("""
            select id from user_account where email_key=? and verified_at is not null and password_hash='unchanged'
            """,UUID.class,address));
        assertEquals(0,db().queryForObject("select count(*) from mail_job where account_id=?",Integer.class,owner));
        assertEquals(0,db().queryForObject("select count(*) from login_session where account_id=?",Integer.class,owner));
    }

    @Test void ownerChoosesPasswordOnlyWhenVerifying() throws Exception {
        send("register",Map.of("email",email,"password",password)).andExpect(status().isBadRequest());
        register().andExpect(status().isAccepted());
        register().andExpect(status().isAccepted());
        login().andExpect(status().isUnauthorized());
        send("verification/resend",Map.of("email",email)).andExpect(status().isAccepted());
        mvc.perform(get("/api/v1/auth/verify")).andExpect(status().isForbidden());
        assertEquals(1,db().queryForObject("select count(*) from user_account where password_hash is null",Integer.class));
        var old = db().queryForObject("select id from user_account where email_key=?",UUID.class,email);
        db().update("update user_account set created_at=now()-interval '49 hours' where email_key=?",email);
        db().update("delete from auth_limit");
        register().andExpect(status().isAccepted());
        assertNotEquals(old,db().queryForObject("select id from user_account where email_key=?",UUID.class,email));
    }
}
