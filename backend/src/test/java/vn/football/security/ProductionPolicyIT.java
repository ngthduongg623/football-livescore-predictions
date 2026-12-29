package vn.football.security;

import java.time.*;
import java.util.*;
import java.security.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

class ProductionPolicyIT extends WebFixture {
    @Override protected String origin() { return "https://scores.example.org"; }

    @Test void secureCookies() throws Exception {
        var csrf=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/auth/csrf").secure(true))
            .andReturn().getResponse();
        assertTrue(csrf.getCookie("XSRF-TOKEN").getSecure());
        var repo=app.getBean(SessionRepository.class);
        var id=app.getBean(JdbcTemplate.class).queryForObject(
            "insert into user_account(email_key,password_hash,verified_at) values('cookie@example.test','hash',now()) returning id",UUID.class);
        var session=repo.issue(id,Instant.now());
        var cookie=new jakarta.servlet.http.Cookie("football_demo",app.getBean(JwtService.class).issue(session));
        var out=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/logout")
            .secure(true).cookie(cookie,csrf.getCookie("XSRF-TOKEN")).header("Origin",origin())
            .header("X-Session-View",session.viewId())
            .header("X-XSRF-TOKEN",new tools.jackson.databind.json.JsonMapper().readTree(csrf.getContentAsString()).at("/data/token").asText()))
            .andReturn().getResponse();
        assertEquals(204,out.getStatus());
        assertTrue(out.getHeaders("Set-Cookie").stream().anyMatch(h->h.startsWith("football_demo=") &&
            h.contains("Secure") && h.contains("HttpOnly") && h.contains("SameSite=Lax") && !h.contains("Domain=")));
    }

    @Test void overlapAndRetirement() throws Exception {
        var repo=app.getBean(SessionRepository.class);
        var id=app.getBean(JdbcTemplate.class).queryForObject(
            "insert into user_account(email_key,password_hash,verified_at) values('rotate@example.test','hash',now()) returning id",UUID.class);
        var session=repo.issue(id,Instant.now());
        var generator=KeyPairGenerator.getInstance("RSA");
        var old=generator.generateKeyPair();
        var fresh=generator.generateKeyPair();
        var clock=Clock.systemUTC();
        var token=new JwtService(old,"real",clock,repo).issue(session);
        var rotated=new JwtService(fresh,"real",clock,repo,old.getPublic());
        var finalKey=new JwtService(fresh,"real",clock,repo);
        assertEquals(id,rotated.verify(token).accountId());
        assertEquals(id,finalKey.verify(rotated.issue(session)).accountId());
        assertThrows(SecurityException.class,()->finalKey.verify(token));
    }
    @Test void rejectUnsafeOriginAndDevelopmentKeys() {
        var env=new MockEnvironment().withProperty("auth.private-path",dir.resolve("private").toString())
            .withProperty("auth.public-path",dir.resolve("public").toString()).withProperty("spring.mail.host","mailpit");
        env.setActiveProfiles("real","production");
        env.setProperty("auth.origin","https://scores.example.org");
        assertThrows(IllegalArgumentException.class,()->AuthProperties.load(env));
        env.withProperty("auth.private-path","/run/secrets/JWT_PRIVATE_KEY")
            .withProperty("auth.public-path","/run/secrets/JWT_PUBLIC_KEY")
            .withProperty("PUBLIC_HOST","scores.example.org")
            .withProperty("spring.mail.host","email-smtp.us-east-1.amazonaws.com")
            .withProperty("spring.mail.port","587").withProperty("auth.from","app@example.org");
        for(String field:List.of("spring.mail.username","spring.mail.password","spring.datasource.password","spring.flyway.password"))
            env.setProperty(field,UUID.randomUUID().toString());
        for(String field:List.of("auth","starttls.enable","starttls.required","ssl.checkserveridentity"))
            env.setProperty("spring.mail.properties.mail.smtp."+field,"true");
        for(String field:List.of("spring.mail.password","spring.mail.username","spring.mail.host","spring.mail.properties.mail.smtp.starttls.required",
                "spring.mail.properties.mail.smtp.ssl.checkserveridentity","auth.private-path","auth.public-path")){
            var before=env.getProperty(field);
            env.setProperty(field,field.contains("properties")?"false":"");
            assertThrows(IllegalArgumentException.class,()->AuthProperties.load(env));
            env.setProperty(field,before);
        }
        for(String origin:List.of("http://localhost:3000","https://other.example.org")){
            env.setProperty("auth.origin",origin);
            assertThrows(IllegalArgumentException.class,()->AuthProperties.load(env));
        }
    }
}
