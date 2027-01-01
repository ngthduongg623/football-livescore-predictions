package vn.football.notifications;

import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import vn.football.security.SessionRepository;
import vn.football.security.SessionRepository.Session;
import vn.football.api.ApiExceptionHandler.Failure;

@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
@RestController
@RequestMapping("/api/v1/notifications/preferences")
public class PreferenceController {
    private final PreferenceRepository prefs;
    private final SessionRepository sessions;
    public PreferenceController(PreferenceRepository prefs,SessionRepository sessions){this.prefs=prefs;this.sessions=sessions;}
    record Change(Boolean enabled,Long version){}

    @GetMapping
    Object list(@AuthenticationPrincipal Session s) {
        return Map.of("data",Map.of("viewId",s.viewId(),"items",prefs.list(s.accountId())),"meta",Map.of());
    }
    @Transactional
    @PutMapping("/{kind}")
    ResponseEntity<?> update(@AuthenticationPrincipal Session s,@PathVariable EventKind kind,@RequestBody Change input) {
        if(input.enabled()==null||input.version()==null||input.version()<0)throw new Failure(400);
        sessions.lockCurrent(s);
        if(!prefs.save(s.accountId(),kind,input.enabled(),input.version()))
            return ResponseEntity.status(409).body(Map.of("error",Map.of("code","VERSION_CONFLICT","message",
                "Tùy chọn vừa thay đổi. Hãy tải lại.","retryable",true)));
        return ResponseEntity.noContent().build();
    }
}
