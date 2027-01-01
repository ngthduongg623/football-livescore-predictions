package vn.football.notifications;

import java.util.Map;
import jakarta.servlet.http.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import vn.football.security.SessionRepository.Session;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/push")
public class DeviceController {
    private final DeviceService devices;
    DeviceController(DeviceService devices){this.devices=devices;}
    static Object response(Object data){return Map.of("data",data,"meta",Map.of());}
    @GetMapping("/config")
    Object config(){return response(Map.of("supported",devices.supported(),"publicKey",devices.publicKey()));}
    @GetMapping("/device")
    Object device(HttpServletRequest q,HttpServletResponse r,@AuthenticationPrincipal Session s){
        return response(devices.state(devices.identify(q,r),s));
    }
    @PutMapping("/device")
    ResponseEntity<?> save(HttpServletRequest q,@AuthenticationPrincipal Session s,@RequestBody DeviceService.Change body){
        var state=devices.save(devices.identify(q,null),s,body);
        return ResponseEntity.status(state.pending()?202:200).body(response(state));
    }
    record Proof(String challenge){}
    record Bind(Long generation){}
    @PostMapping("/device/confirm") @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(HttpServletRequest q,@RequestBody Proof proof){devices.confirm(devices.identify(q,null),proof.challenge());}
    @PostMapping("/device/bind") @ResponseStatus(HttpStatus.NO_CONTENT)
    void bind(HttpServletRequest q,@AuthenticationPrincipal Session s,@RequestBody Bind body){
        devices.bind(devices.identify(q,null),body.generation(),s);
    }
}
