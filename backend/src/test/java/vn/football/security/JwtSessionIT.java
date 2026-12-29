package vn.football.security;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import java.time.*;
import java.util.*;
import java.security.*;
import org.springframework.jdbc.core.JdbcTemplate;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.*;

class JwtSessionIT extends WebFixture {
    @Test void validateEveryClaimAndSession() throws Exception {
        var now = Instant.parse("2030-01-01T00:00:00Z");
        var clock = Clock.fixed(now, ZoneOffset.UTC);
        var db = app.getBean(JdbcTemplate.class);
        var repo = app.getBean(SessionRepository.class);
        var id = db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values('x@test.local','hash',now()) returning id",UUID.class);
        var session = repo.issue(id,now);
        var keys = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        var jwt = new JwtService(keys,"demo",clock,repo);
        var valid = jwt.issue(session);
        assertEquals(id,jwt.verify(valid).accountId());
        assertThrows(SecurityException.class,()->new JwtService(keys,"free",clock,repo).verify(valid));
        assertThrows(SecurityException.class,()->new JwtService(keys,"demo",Clock.offset(clock,Duration.ofMinutes(30)),repo).verify(valid));
        assertThrows(SecurityException.class,()->repo.lock(id,session.sid(),UUID.randomUUID(),now));
        var parsed = SignedJWT.parse(valid);
        for (var field : List.of("sub","sid","aud","iss","exp","nbf","iat","kid","alg","signature")) {
            var claims = new JWTClaimsSet.Builder(parsed.getJWTClaimsSet());
            switch (field) {
                case "exp" -> claims.expirationTime(Date.from(now));
                case "nbf" -> claims.notBeforeTime(Date.from(now.plusSeconds(30)));
                case "iat" -> claims.issueTime(Date.from(now.plusSeconds(30)));
                case "aud","iss","sub","sid" -> claims.claim(field,UUID.randomUUID().toString());
            }
            var header = new JWSHeader.Builder(field.equals("alg") ? JWSAlgorithm.RS512 : JWSAlgorithm.RS256)
                .keyID(field.equals("kid") ? "other" : parsed.getHeader().getKeyID()).build();
            var bad = new SignedJWT(header,claims.build());
            bad.sign(new RSASSASigner(field.equals("signature") ? KeyPairGenerator.getInstance("RSA").generateKeyPair().getPrivate() : keys.getPrivate()));
            assertThrows(SecurityException.class,()->jwt.verify(bad.serialize()), field);
        }
        repo.revoke(id,session.sid(),session.viewId(),now);
        assertThrows(SecurityException.class,()->jwt.verify(valid));
    }
}
