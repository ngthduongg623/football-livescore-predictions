package vn.football.account;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.system.*;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(OutputCaptureExtension.class)
class AuthLoggingTest {
    @Test void redactedIndicators(CapturedOutput output) throws Exception {

        var cause=new RuntimeException("synthetic-secret@example.test #token=must-not-log");
        AuthTelemetry.smtpFailure(1,cause);
        AuthTelemetry.queue(3L,90L);
        AuthTelemetry.limited(900);
        assertTrue(output.getAll().contains("smtp_failure attempt=1"));
        assertTrue(output.getAll().contains("pending=3 oldest_seconds=90"));
        assertTrue(output.getAll().contains("login_limited seconds=900"));
        assertFalse(output.getAll().contains("synthetic-secret"));
        assertFalse(output.getAll().contains("must-not-log"));
    }

    @Test void onlyFourConcurrentHashes() throws Exception {
        var policy=new CredentialPolicy();
        var bounded=CredentialPolicy.class.getDeclaredMethod("bounded",java.util.function.Supplier.class);
        bounded.setAccessible(true);
        var active=new AtomicInteger();
        var peak=new AtomicInteger();
        var gate=new CountDownLatch(1);
        var ready=new CountDownLatch(4);
        try(var pool=Executors.newFixedThreadPool(12)) {
            var futures=new java.util.ArrayList<Future<?>>();
            for(int i=0;i<12;i++) futures.add(pool.submit(()->bounded.invoke(policy,(java.util.function.Supplier<Integer>)()->{
                peak.accumulateAndGet(active.incrementAndGet(),Math::max);
                ready.countDown();
                try {gate.await(5,TimeUnit.SECONDS);}catch(InterruptedException ex){throw new AssertionError(ex);}
                return active.decrementAndGet();
            })));
            assertTrue(ready.await(4,TimeUnit.SECONDS));
            gate.countDown();
            for(var f:futures) f.get();
        }
        assertEquals(4,peak.get());
    }
}
