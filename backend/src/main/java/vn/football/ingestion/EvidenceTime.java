package vn.football.ingestion;

import java.time.*;

public final class EvidenceTime {
    private EvidenceTime() {}

    public static void check(Instant at,Duration ttl) {
        Instant now=Instant.now();
        if (at.isAfter(now)) throw new IllegalStateException("FUTURE_EVIDENCE");
        if (!at.plus(ttl).isAfter(now)) throw new IllegalStateException("EXPIRED_EVIDENCE");
    }
}
