package vn.football.security;

import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class CsrfController {
    private final AuthProperties auth;
    public CsrfController(AuthProperties auth) { this.auth = auth; }

    @GetMapping("/api/v1/auth/csrf")
    public Map<String,?> token(CsrfToken csrf) {
        return Map.of("data",Map.of("token",csrf.getToken()),
            "meta",Map.of("mode",auth.mode().toUpperCase(java.util.Locale.ROOT)));
    }
}
