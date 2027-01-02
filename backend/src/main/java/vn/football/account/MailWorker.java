package vn.football.account;

import org.springframework.mail.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import vn.football.security.AuthProperties;

@Component
@EnableScheduling
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(type=org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(name="auth.worker",matchIfMissing=true)
class MailWorker {
    private final MailSender mail;
    private final ChallengeService challenges;
    private final AuthProperties auth;
    private final String from;
    MailWorker(MailSender mail,ChallengeService challenges,AuthProperties auth,
               @org.springframework.beans.factory.annotation.Value("${auth.from:no-reply@example.test}") String from) {
        this.mail=mail; this.challenges=challenges; this.auth=auth; this.from=from;
    }

    @Scheduled(fixedDelay=1000)
    public void deliver() {
        var delivery=challenges.claim();
        if(delivery==null) return;
        boolean sent=false;
        try {
            boolean verify=delivery.purpose().equals("VERIFY");
            String action=verify?"verify":"reset";
            String link=auth.origin()+"/auth/"+action+"#token="+delivery.token();
            String template=new ClassPathResource("mail/"+action+".txt").getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            var message=new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(delivery.email());
            message.setSubject(verify?"Scoreboard · Xác minh email":"Scoreboard · Đặt lại mật khẩu");
            message.setText(template.replace("{link}",link));
            if(!challenges.stillLeased(delivery)) return;
            mail.send(message);
            sent=true;
        } catch (Exception e) {
            AuthTelemetry.smtpFailure(delivery.attempt(),e);
        }
        challenges.finish(delivery,sent);
    }
}
