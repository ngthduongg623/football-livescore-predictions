package vn.football.account;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.authentication.BadCredentialsException;
import java.util.Map;

@RestControllerAdvice(basePackages="vn.football.account")
@org.springframework.core.annotation.Order(0)
class AuthErrors {
    static String field(Map<String,String> body,String name,int size) {
        String value=body.get(name);
        if(value==null || body.size()!=size) throw new IllegalArgumentException();
        return value;
    }

    @ExceptionHandler({IllegalArgumentException.class, org.springframework.http.converter.HttpMessageNotReadableException.class,
        BadCredentialsException.class, AuthLimiter.Limited.class, ChallengeService.InvalidLink.class, SecurityException.class})
    ResponseEntity<?> handle(Exception ex) {
        if(ex instanceof AuthLimiter.Limited limit)
            return ResponseEntity.status(429).header("Retry-After",Integer.toString(limit.seconds))
                .body(error("RATE_LIMITED","Bạn đã thử quá nhiều lần. Vui lòng thử lại sau."));
        if(ex instanceof ChallengeService.InvalidLink)
            return ResponseEntity.badRequest().body(error("INVALID_LINK","Liên kết không hợp lệ hoặc hết hạn. Hãy yêu cầu thư mới."));
        if(ex instanceof BadCredentialsException)
            return ResponseEntity.status(401).body(error("INVALID_CREDENTIALS","Email hoặc mật khẩu không đúng. Nếu chưa xác minh, hãy kiểm tra thư."));
        if(ex instanceof SecurityException)
            return ResponseEntity.status(401).body(error("SESSION_REQUIRED","Vui lòng đăng nhập lại."));
        return ResponseEntity.badRequest().body(error("INVALID_INPUT","Kiểm tra email và mật khẩu từ 15 đến 128 ký tự."));
    }

    private Map<String,?> error(String code,String message) {
        return Map.of("error",Map.of("code",code,"message",message,"retryable",false));
    }
}
