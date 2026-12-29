package vn.football.account;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class RegistrationContractIT extends AccountFixture {
    @Test void ownerChoosesPasswordOnlyWhenVerifying() throws Exception {
        send("register",Map.of("email",email,"password",password)).andExpect(status().isBadRequest());
        register().andExpect(status().isAccepted());
        register().andExpect(status().isAccepted());
        login().andExpect(status().isUnauthorized());
        send("verification/resend",Map.of("email",email)).andExpect(status().isAccepted());
        mvc.perform(get("/api/v1/auth/verify")).andExpect(status().isForbidden());
        assertEquals(1,db().queryForObject("select count(*) from user_account where password_hash is null",Integer.class));
        var old = db().queryForObject("select id from user_account",UUID.class);
        db().update("update user_account set created_at=now()-interval '49 hours'");
        db().update("delete from auth_limit");
        register().andExpect(status().isAccepted());
        assertNotEquals(old,db().queryForObject("select id from user_account",UUID.class));
    }
}
