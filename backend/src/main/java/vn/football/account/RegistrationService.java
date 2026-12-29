package vn.football.account;

import org.springframework.stereotype.Service;

@Service
record RegistrationService(AccountRepository accounts,CredentialPolicy policy,AuthLimiter limiter,ChallengeService challenges) {
    void request(String email,String ip,boolean create) {
        var normalized=policy.email(email);
        if(limiter.mail(normalized,ip)) accounts.enqueue(normalized,"VERIFY",create);
    }

    void complete(String token,String password) {
        if(!token.matches("[A-Za-z0-9_-]{43}")) throw new ChallengeService.InvalidLink();
        challenges.consume(token,"VERIFY",policy.hash(password));
    }
}
