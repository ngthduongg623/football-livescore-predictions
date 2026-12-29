package vn.football.security;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.*;
import com.nimbusds.jwt.*;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.util.*;

public final class JwtService {
    private final Clock clock;
    private final SessionRepository sessions;
    private final String issuer, audience, kid;
    private final RSASSASigner signer;
    private final Map<String,RSASSAVerifier> trusted = new HashMap<>();

    private String trust(PublicKey key) throws GeneralSecurityException {
        var id=Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(key.getEncoded()));
        trusted.put(id,new RSASSAVerifier((RSAPublicKey)key));
        return id;
    }

    JwtService(KeyPair keys, String mode, Clock clock, SessionRepository sessions) throws GeneralSecurityException {
        this(keys,mode,clock,sessions,null);
    }

    JwtService(KeyPair keys,String mode,Clock clock,SessionRepository sessions,PublicKey previous) throws GeneralSecurityException {
        this.sessions = sessions;
        this.clock = clock;
        issuer = "football:" + mode;
        audience = issuer + ":api";
        kid=trust(keys.getPublic());
        if(previous!=null) trust(previous);
        signer = new RSASSASigner(keys.getPrivate());

    }

    public String issue(SessionRepository.Session session) {
        var token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(kid).build(),
            new JWTClaimsSet.Builder().issuer(issuer).audience(audience)
                .subject(session.accountId().toString()).claim("sid",session.sid().toString())
                .issueTime(Date.from(session.issued())).notBeforeTime(Date.from(session.issued()))
                .expirationTime(Date.from(session.expires())).build());
        try {
            token.sign(signer);
            return token.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot sign session",e);
        }
    }

    public SessionRepository.Session verify(String encoded) {
        try {
            var token = SignedJWT.parse(encoded);
            var header = token.getHeader();
            var verifier=trusted.get(header.getKeyID());
            if (!JWSAlgorithm.RS256.equals(header.getAlgorithm()) || verifier==null
                || !token.verify(verifier)) throw new SecurityException();
            var claims = token.getJWTClaimsSet();
            var now = clock.instant();
            var issued = claims.getIssueTime().toInstant();
            var expires = claims.getExpirationTime().toInstant();
            if (!issuer.equals(claims.getIssuer()) || !List.of(audience).equals(claims.getAudience())
                || !issued.equals(claims.getNotBeforeTime().toInstant()) || issued.isAfter(now)
                || !issued.plusSeconds(1800).equals(expires) || !now.isBefore(expires)) throw new SecurityException();
            var session = sessions.active(UUID.fromString(claims.getSubject()),
                UUID.fromString(claims.getStringClaim("sid")),now);
            if (!issued.equals(session.issued()) || !expires.equals(session.expires())) throw new SecurityException();
            return session;
        } catch (JOSEException | java.text.ParseException | IllegalArgumentException | NullPointerException e) {
            throw new SecurityException();
        }
    }
}
