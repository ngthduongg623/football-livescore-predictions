package vn.football.account;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
class CredentialPolicyTest {
    @Test void boundaries() {
        var policy=new CredentialPolicy();
        assertEquals("a.b+x@example.test",policy.email(" A.B+X@EXAMPLE.TEST "));
        assertThrows(IllegalArgumentException.class,()->policy.email("a@b\nCc: x@y"));
        for(int n:List.of(14,129)) assertThrows(IllegalArgumentException.class,()->policy.hash("a".repeat(n)));
        for(int n:List.of(15,128)) {
            String pass=" "+"a".repeat(n-1);
            var hash=policy.hash(pass);
            assertTrue(hash.startsWith("$argon2id$"));
            assertTrue(policy.matches(pass,hash));
            assertFalse(policy.matches(pass.strip(),hash));
        }
    }
}
