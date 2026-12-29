package vn.football.account;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.concurrent.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MailWorkerIT extends AccountFixture {
    @Test void workersCompeteAndRecoverFromInterruptedDelivery() throws Exception {
        String address="worker@example.test";
        send("register",Map.of("email",address)).andExpect(status().isAccepted());
        var service=app.getBean(ChallengeService.class);
        var props=app.getBean(vn.football.security.AuthProperties.class);
        var entered=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        var tokens=new CopyOnWriteArrayList<String>();
        var sender=new org.springframework.mail.MailSender() {
            public void send(org.springframework.mail.SimpleMailMessage... messages) {
                for(var message:messages) send(message);
            }
            public void send(org.springframework.mail.SimpleMailMessage message) {
                tokens.add(message.getText().split("#token=")[1].strip().split("\\s+")[0]);
                switch(calls.incrementAndGet()) {
                    case 1 -> {
                        entered.countDown();
                        try { assertTrue(release.await(10,TimeUnit.SECONDS)); }
                        catch(InterruptedException e) { throw new AssertionError(e); }
                    }
                    case 2 -> throw new org.springframework.mail.MailSendException("timeout");
                    case 3 -> throw new SimulatedStop();
                }
            }
        };
        var first=new MailWorker(sender,service,props,"test@example.test");
        var second=new MailWorker(sender,service,props,"test@example.test");
        try(var executor=Executors.newSingleThreadExecutor()) {
            var pending=executor.submit(first::deliver);
            try {
                assertTrue(entered.await(10,TimeUnit.SECONDS));
                second.deliver();
                assertEquals(1,calls.get());
            } finally { release.countDown(); }
            pending.get();
        }
        db().update("delete from auth_limit");
        send("verification/resend",Map.of("email",address)).andExpect(status().isAccepted());
        second.deliver();
        assertEquals(1,db().queryForObject("select count(*) from mail_challenge where state='ACTIVE' and token_hash=?",
            Integer.class,AccountRepository.digest(tokens.getFirst())));
        db().update("update mail_job set next_try_at=now() where state='RETRY'");
        assertThrows(SimulatedStop.class,first::deliver);
        assertEquals(1,db().update("update mail_job set lease_until=now()-interval '1 second' where state='LEASED'"));
        second.deliver();
        assertEquals(4,calls.get());
        for(String stale:tokens.subList(0,3))
            send("verify",Map.of("token",stale,"password",password)).andExpect(status().isBadRequest());
        send("verify",Map.of("token",tokens.getLast(),"password",password)).andExpect(status().isNoContent());
        db().update("delete from auth_limit");
    }
    private static class SimulatedStop extends Error {}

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
