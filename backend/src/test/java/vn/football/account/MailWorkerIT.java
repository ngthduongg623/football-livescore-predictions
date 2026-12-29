package vn.football.account;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.concurrent.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MailWorkerIT extends AccountFixture {
    @Test void leasesAndConsumption() throws Exception {
        register().andExpect(status().isAccepted());
        var service=app.getBean(ChallengeService.class);
        var old=service.claim();
        assertNull(service.claim());
        service.finish(old,true);
        db().update("delete from auth_limit");
        send("verification/resend",Map.of("email",email)).andExpect(status().isAccepted());
        var retry=service.claim();
        service.finish(retry,false);
        assertEquals(1,db().queryForObject("select count(*) from mail_challenge where state='ACTIVE'",Integer.class));
        db().update("update mail_job set next_try_at=now() where state='RETRY'");
        var late=service.claim();
        db().update("update mail_job set lease_until=now()-interval '1 minute' where state='LEASED'");
        var latest=service.claim();
        service.finish(latest,true);
        service.finish(late,true);
        send("verify",Map.of("token",old.token(),"password",password)).andExpect(status().isBadRequest());
        send("reset-password",Map.of("token",latest.token(),"newPassword",password)).andExpect(status().isBadRequest());
        try(var pool=Executors.newFixedThreadPool(2)) {
            Callable<Integer> attempt=()->send("verify",Map.of("token",latest.token(),"password",password))
                .andReturn().getResponse().getStatus();
            var results=pool.invokeAll(List.of(attempt,attempt));
            assertEquals(Set.of(204,400),Set.of(results.get(0).get(),results.get(1).get()));
        }
        login().andExpect(status().isOk());
        assertNull(service.claim());
    }
}
