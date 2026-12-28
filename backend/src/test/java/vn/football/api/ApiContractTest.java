package vn.football.api;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiContractTest {
    @RestController
    static class Probe {
        @GetMapping("/probe")
        ApiResponse<?> probe(@RequestParam int status) {
            if (status != 200) throw new ApiExceptionHandler.Failure(status);
            return new ApiResponse<>(List.of(), new ApiResponse.Meta("REAL", Instant.EPOCH, true));
        }
    }

    @Test
    void returnsMetadataAndSafeErrors() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new Probe()).setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(get("/probe?status=200")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data").isEmpty()).andExpect(jsonPath("$.meta.mode").value("REAL"))
            .andExpect(jsonPath("$.meta.confirmedAt").value("1970-01-01T00:00:00Z"))
            .andExpect(jsonPath("$.meta.stale").value(true));
        for (int code : new int[]{400,404,409,503}) {
            mvc.perform(get("/probe?status=" + code)).andExpect(status().is(code))
                .andExpect(jsonPath("$.error.code").isString())
                .andExpect(jsonPath("$.error.message").isString())
                .andExpect(jsonPath("$.error.retryable").value(code == 503));
        }
        mvc.perform(get("/probe?status=oops")).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.retryable").value(false));
    }
}
