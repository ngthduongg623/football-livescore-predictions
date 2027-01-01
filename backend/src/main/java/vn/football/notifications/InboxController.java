package vn.football.notifications;

import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import vn.football.security.SessionRepository.Session;
import vn.football.api.ApiExceptionHandler.Failure;

@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
@RestController
@RequestMapping("/api/v1/notifications")
public class InboxController {
    private final InboxRepository inbox;
    public InboxController(InboxRepository inbox){this.inbox=inbox;}
    record Operation(UUID operationId){}

    @GetMapping
    Object list(@AuthenticationPrincipal Session s,@RequestParam(required=false) UUID before,
                @RequestParam(defaultValue="20") int limit) {
        return inbox.list(s,before,limit);
    }

    @PutMapping("/{id}/read") @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@AuthenticationPrincipal Session s,@PathVariable UUID id){inbox.read(s,id);}

    @PutMapping("/read-all") @ResponseStatus(HttpStatus.NO_CONTENT)
    void all(@AuthenticationPrincipal Session s,@RequestBody Operation op) {
        if(op.operationId()==null)throw new Failure(400);
        inbox.readAll(s,op.operationId());
    }
}
