package vn.football.notifications;

import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import vn.football.security.SessionRepository.Session;
import vn.football.api.ApiExceptionHandler.Failure;

@RestController
@ConditionalOnWebApplication
public class DeliveryController {
    private final DeliveryRepository repo;
    private final DeviceService devices;
    DeliveryController(DeliveryRepository repo,DeviceService devices){this.repo=repo;this.devices=devices;}

    @GetMapping("/api/v1/push/deliveries/{id}")
    Object content(@PathVariable UUID id,HttpServletRequest req,@AuthenticationPrincipal Session s){
        UUID device=devices.identify(req,null);
        var rows=repo.database().query("""
            select l.digest_body,l.digest_date,l.inbox_id,l.deadline,e.kind,e.context->>'home',e.context->>'away',
                e.after_state->>'home',e.after_state->>'away',l.digest_start,l.due_at,e.context->>'simulated'
            from delivery l join push_device d on l.device_id=d.id left join football_event e on e.id=l.event_id
            where l.id=? and d.id=? and d.sid is not distinct from ?::uuid and l.status in ('SENDING','ACCEPTED') and %s
            """.formatted(DeliveryRepository.VALID),(r,n)->{
                boolean personal=r.getObject(3)!=null;
                String title=personal?r.getString(6)+" – "+r.getString(7):"Kết quả bóng đá";
                String body=personal?EventKind.valueOf(r.getString(5)).label():r.getString(1);
                if(personal && r.getString(8)!=null)body+=" "+r.getString(8)+"–"+r.getString(9);
                if(r.getBoolean(12))title="Dữ liệu mẫu · "+title;
                String url=personal?"/notifications?open="+r.getString(3):
                    "/?date="+r.getString(2)+"&fromTime="+r.getTimestamp(10).getTime()+"&toTime="+r.getTimestamp(11).getTime();
                return Map.of("title",title,"body",body,"url",url,"tag",id,"personal",personal,
                    "expiresAt",r.getTimestamp(4).toInstant().toString());
            },id,device,s==null?null:s.sid());
        if(rows.isEmpty())throw new Failure(404);
        return DeviceController.response(rows.getFirst());
    }
}
