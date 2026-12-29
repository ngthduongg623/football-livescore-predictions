package vn.football.account;

import org.springframework.stereotype.Service;

@Service
record RecoveryService(AccountRepository accounts,CredentialPolicy policy,AuthLimiter limiter,ChallengeService challenges) {
    void request(String email,String ip) {
        var normalized=policy.email(email);
        if(limiter.mail(normalized,ip)) accounts.enqueue(normalized,"RESET",false);
    }

    void complete(String token,String password) {
        if(!token.matches("[A-Za-z0-9_-]{43}")) throw new ChallengeService.InvalidLink();
        // Hash outside the transaction. The locked consume rechecks the challenge
        // and revokes every session before committing the new credential.
        String replacement=policy.hash(password);
        challenges.consume(token,"RESET",replacement);
    }
}
