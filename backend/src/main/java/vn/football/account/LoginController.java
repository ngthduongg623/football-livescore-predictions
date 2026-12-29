package vn.football.account;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import jakarta.servlet.http.*;
import java.util.*;

import vn.football.security.*;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ResponseCookie;

@RestController
@RequestMapping("/api/v1/auth")
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(type=org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
class LoginController {
    private final LoginService service;
    private final CredentialPolicy policy;
    private final AuthProperties auth;
    private final JwtService jwt;
    private final CookieCsrfTokenRepository csrf;
    LoginController(LoginService service, CredentialPolicy policy, AuthProperties auth,
                    JwtService jwt,CookieCsrfTokenRepository csrf){
        this.service=service;this.policy=policy;this.auth=auth;this.jwt=jwt;this.csrf=csrf;
    }

    private void change(HttpServletRequest req,HttpServletResponse res,String token) {
        csrf.saveToken(null,req,res);
        var cookie=ResponseCookie.from(auth.cookieName(),token).httpOnly(true).secure(auth.secure())
            .sameSite("Lax").path("/api/v1").maxAge(token.isEmpty()?0:1800).build();
        res.addHeader("Set-Cookie",cookie.toString());
    }

    @PostMapping("/login")
    Map<String,?> login(@RequestBody Map<String,String> body,HttpServletRequest req,HttpServletResponse res){
        String email=policy.email(AuthErrors.field(body,"email",2));
        var session=service.login(email,AuthErrors.field(body,"password",2),ClientAddress.of(req));
        change(req,res,jwt.issue(session));
        return payload(email,session);
    }

    @GetMapping("/session")
    Map<String,?> current(@AuthenticationPrincipal SessionRepository.Session session) {
        return payload(service.email(session),session);
    }

    private Map<String,?> payload(String email,SessionRepository.Session session) {
        return Map.of("data",Map.of("email",email,"viewId",session.viewId(),"expiresAt",session.expires()),
            "meta",Map.of("mode",auth.mode().toUpperCase(Locale.ROOT)));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@AuthenticationPrincipal SessionRepository.Session session,
                               HttpServletRequest req,HttpServletResponse res) {
        service.logout(session);
        change(req,res,"");
        return ResponseEntity.noContent().build();
    }
}
