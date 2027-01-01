package vn.football.notifications;

import java.util.Map;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;

@RestControllerAdvice(assignableTypes={InboxController.class,PreferenceController.class,DeviceController.class,DeliveryController.class})
class NotificationErrors {
    @ExceptionHandler(DeviceService.Problem.class)
    ResponseEntity<?> device(DeviceService.Problem p){
        return ResponseEntity.status(p.status).body(Map.of("error",Map.of("code",p.code,
            "message",p.getMessage(),"retryable",p.status>=409)));
    }
    @ExceptionHandler(SecurityException.class)
    ResponseEntity<?> expired(){
        return ResponseEntity.status(401).body(Map.of("error",Map.of("code","SESSION_REQUIRED","message","Hãy đăng nhập lại","retryable",false)));
    }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<?> invalid(){
        return ResponseEntity.badRequest().body(Map.of("error",Map.of("code","INVALID_INPUT","message","Dữ liệu không hợp lệ","retryable",false)));
    }
}
