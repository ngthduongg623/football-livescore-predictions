package vn.football.account;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.concurrent.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class RateLimitIT extends AccountFixture {
    @Test void limits() throws Exception {
        try(var pool=Executors.newFixedThreadPool(4)) {
            Callable<Integer> mail=()->register().andReturn().getResponse().getStatus();
            for(var result:pool.invokeAll(Collections.nCopies(4,mail))) assertEquals(202,result.get());
        }
        assertEquals(1,db().queryForObject("select count(*) from mail_job",Integer.class));
        for(int i=0;i<5;i++) login().andExpect(status().isUnauthorized());
        login().andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        db().update("update auth_limit set window_start=window_start-interval '1 day'");
        login().andExpect(status().isUnauthorized());
    }
}
