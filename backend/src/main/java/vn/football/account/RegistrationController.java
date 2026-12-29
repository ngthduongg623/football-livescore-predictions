package vn.football.account;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import jakarta.servlet.http.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/auth")
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(type=org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
record RegistrationController(RegistrationService service,vn.football.security.AuthProperties auth) {
    @PostMapping({"/register","/verification/resend"})
    ResponseEntity<?> request(@RequestBody Map<String,String> body,HttpServletRequest req) {
        service.request(AuthErrors.field(body,"email",1),ClientAddress.of(req),req.getRequestURI().endsWith("/register"));
        return ResponseEntity.accepted().body(Map.of("data",Map.of("message","Nếu đủ điều kiện, hãy kiểm tra email."),
            "meta",Map.of("mode",auth.mode().toUpperCase(Locale.ROOT))));
    }

    @PostMapping("/verify")
    ResponseEntity<Void> complete(@RequestBody Map<String,String> body) {
        service.complete(AuthErrors.field(body,"token",2),AuthErrors.field(body,"password",2));
        return ResponseEntity.noContent().build();
    }
}
