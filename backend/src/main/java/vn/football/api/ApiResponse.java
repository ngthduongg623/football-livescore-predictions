package vn.football.api;

import java.time.Instant;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;

public record ApiResponse<T>(T data, Meta meta) {
    public record Meta(String mode, Instant confirmedAt, boolean stale,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> unconfirmedLeagueIds) {
        public Meta(String mode, Instant confirmedAt, boolean stale) {
            this(mode,confirmedAt,stale,List.of());
        }
    }
}
