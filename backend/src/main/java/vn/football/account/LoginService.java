package vn.football.account;

import java.time.Clock;
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.football.security.SessionRepository;

@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(type=org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
class LoginService implements AuthenticationManager {
    private final AccountRepository accounts;
    private final SessionRepository sessions;
    private final CredentialPolicy policy;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final String dummy;
    private final AuthLimiter limiter;

    LoginService(AccountRepository accounts,SessionRepository sessions,CredentialPolicy policy,
                 TransactionTemplate tx,Clock clock,AuthLimiter limiter) {
        this.accounts=accounts;this.sessions=sessions;this.policy=policy;this.tx=tx;
        this.clock=clock;this.limiter=limiter;
        dummy=policy.hash(java.util.UUID.randomUUID().toString());
    }

    @Override public Authentication authenticate(Authentication input) {
        var user=accounts.find(input.getName());
        String hash=user==null?null:user.hash();
        if(!policy.matches((String)input.getCredentials(),hash==null?dummy:hash) || hash==null)
            throw new BadCredentialsException("Invalid credentials");
        return tx.execute(status->{
            var locked=accounts.lock(user.id());
            if(locked==null || !hash.equals(locked.hash())) throw new BadCredentialsException("Changed");
            var session=sessions.issue(user.id(),clock.instant());
            return UsernamePasswordAuthenticationToken.authenticated(session,null,java.util.List.of());
        });
    }

    SessionRepository.Session login(String email,String password,String ip) {
        limiter.login(email,ip);
        var result=authenticate(UsernamePasswordAuthenticationToken.unauthenticated(email,password));
        limiter.success(email,ip);
        return (SessionRepository.Session)result.getPrincipal();
    }

    String email(SessionRepository.Session session) {
        return tx.execute(txStatus -> {
            sessions.lockCurrent(session);
            return accounts.lock(session.accountId()).email();
        });
    }

    void logout(SessionRepository.Session session) {
        sessions.logout(session);
    }
}
