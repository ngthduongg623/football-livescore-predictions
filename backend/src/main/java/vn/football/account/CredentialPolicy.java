package vn.football.account;

import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
class CredentialPolicy {
    private final Argon2PasswordEncoder encoder = new Argon2PasswordEncoder(16,32,1,19456,2);
    private final Semaphore slots = new Semaphore(4,true);

    String email(String value) {
        String key = value.strip().toLowerCase(Locale.ROOT);
        if (key.length()>254 || !key.matches("[a-z0-9._%+'-]{1,64}@[a-z0-9-]+(\\.[a-z0-9-]+)+")
            || key.startsWith(".") || key.contains("..") || key.contains(".@")) throw new IllegalArgumentException();
        return key;
    }

    private <T> T bounded(Supplier<T> fn) {
        slots.acquireUninterruptibly();
        try { return fn.get(); } finally { slots.release(); }
    }

    String hash(String value) {
        int size = value.codePointCount(0,value.length());
        if (size<15 || size>128) throw new IllegalArgumentException();
        return bounded(() -> encoder.encode(value));
    }

    boolean matches(String value, String hash) {
        return value.length()<=256 && bounded(() -> encoder.matches(value,hash));
    }
}
