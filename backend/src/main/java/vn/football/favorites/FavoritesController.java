package vn.football.favorites;

import java.time.*;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.football.api.ApiExceptionHandler.Failure;
import vn.football.api.ApiResponse;
import vn.football.security.SessionRepository.Session;

@RestController
@RequestMapping("/api/v1/favorites")
public class FavoritesController {
    private final FavoritesService service;

    FavoritesController(FavoritesService service) { this.service=service; }

    private void validate(HttpServletRequest request,int count) {
        if(request.getParameterMap().size()!=count || request.getContentLengthLong()>0 ||
            request.getHeader("Transfer-Encoding")!=null ||
            request.getParameterMap().values().stream().anyMatch(v->v.length!=1))
            throw new IllegalArgumentException();
    }

    @GetMapping
    ApiResponse<?> summary(@AuthenticationPrincipal Session session,HttpServletRequest request) {
        validate(request,0);
        return service.summary(session);
    }

    @GetMapping("/matches")
    ApiResponse<?> day(@AuthenticationPrincipal Session session,HttpServletRequest request) {
        validate(request,2);
        String date=request.getParameter("date"),tz=request.getParameter("tz");
        if(date==null || !date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") ||
            tz==null || !ZoneId.getAvailableZoneIds().contains(tz)) throw new IllegalArgumentException();
        return service.day(session,LocalDate.parse(date),ZoneId.of(tz));
    }

    @RequestMapping(value="/{kind:teams|matches|leagues}/{id}",method={RequestMethod.PUT,RequestMethod.DELETE})
    ResponseEntity<Void> change(@AuthenticationPrincipal Session session,HttpServletRequest request,
            @PathVariable String kind,@PathVariable String id) {
        validate(request,0);
        if(!id.matches("[1-9][0-9]*")) throw new IllegalArgumentException();
        service.change(session,SelectionRepository.Kind.valueOf(kind),Long.parseLong(id),request.getMethod().equals("PUT"));
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler({IllegalArgumentException.class,DateTimeException.class,SelectionRepository.MissingTarget.class,
        SecurityException.class,Failure.class,DataAccessException.class})
    ResponseEntity<?> error(RuntimeException ex) {
        if(ex instanceof SecurityException) return failure(401,"SESSION_REQUIRED","Hãy đăng nhập lại");
        if(ex instanceof SelectionRepository.MissingTarget) return failure(404,"TARGET_NOT_FOUND","Mục không còn khả dụng");
        if(ex instanceof Failure || ex instanceof DataAccessException) return failure(503,"UNAVAILABLE","Dữ liệu chưa sẵn sàng");
        return failure(400,"INVALID_INPUT","Tham số không hợp lệ");
    }

    private ResponseEntity<?> failure(int status,String code,String message) {
        return ResponseEntity.status(status).body(Map.of("error",Map.of("code",code,"message",message,"retryable",status==503)));
    }
}
