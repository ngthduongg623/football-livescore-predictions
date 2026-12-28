package vn.football.api;

import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {
    public record DateRange(LocalDate from, LocalDate to) {}

    public static class OutsideSchedule extends RuntimeException {
        private final List<DateRange> ranges;
        public OutsideSchedule(List<DateRange> ranges) {
            this.ranges = List.copyOf(ranges);
        }
    }

    @ExceptionHandler(OutsideSchedule.class)
    ResponseEntity<?> outsideSchedule(OutsideSchedule ex) {
        return ResponseEntity.badRequest().body(Map.of("error", Map.of("code","DATE_OUT_OF_RANGE",
            "message","Ngày nằm ngoài phạm vi dữ liệu","retryable",false,"supportedRanges",ex.ranges)));
    }

    public static class Failure extends RuntimeException {
        private final int status;

        public Failure(int status) {
            this.status = status;
        }
    }

    record ErrorBody(String code, String message, boolean retryable) {}
    record Envelope(ErrorBody error) {}

    @ExceptionHandler({ServletRequestBindingException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Envelope> invalid() {
        return failure(new Failure(400));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<Envelope> missing() {
        return failure(new Failure(404));
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<Envelope> unavailable() {
        return failure(new Failure(503));
    }

    @ExceptionHandler(Failure.class)
    ResponseEntity<Envelope> failure(Failure ex) {
        ErrorBody body = switch (ex.status) {
            case 400 -> new ErrorBody("INVALID_REQUEST", "Tham số không hợp lệ", false);
            case 404 -> new ErrorBody("NOT_FOUND", "Không tìm thấy dữ liệu", false);
            case 409 -> new ErrorBody("SCENARIO_VERSION", "Hãy chọn lại kịch bản", false);
            default -> new ErrorBody("DATA_UNAVAILABLE", "Dữ liệu chưa sẵn sàng", true);
        };
        return ResponseEntity.status(ex.status).body(new Envelope(body));
    }
}
