package vn.football.api;

import java.time.Instant;

public record ApiResponse<T>(T data, Meta meta) {
    public record Meta(String mode, Instant confirmedAt, boolean stale) {}
}
