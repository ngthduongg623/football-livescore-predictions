package vn.football.ingestion;

import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Cache only complete validated page sets. Never join offsets fetched on different attempts. */
final class CoverageProgress extends HighlightlyClient {
    private final JdbcTemplate db;
    private final UUID batch;
    private final JsonMapper json;
    private final HighlightlyClient origin;
    private Duration ttl=Duration.ofDays(1);
    Instant oldest=Instant.MAX;

    CoverageProgress(JdbcTemplate db,UUID batch,JsonMapper json,HighlightlyClient origin) {
        super(null,"",null,json,ms->{});
        this.db=db; this.batch=batch; this.json=json; this.origin=origin;
    }

    void start(Duration age) { ttl=age; oldest=Instant.MAX; }

    private JsonNode cached(String path,Map<String,?> params,Supplier<JsonNode> fetch) {
        String key=json.writeValueAsString(new TreeMap<>(params));
        var entries=db.queryForList("""
            select payload::text body,fetched_at from highlightly_progress where batch_id=? and path=? and params=?::jsonb
                and fetched_at>?
            """,batch,path,key,Timestamp.from(Instant.now().minus(ttl)));
        JsonNode body;
        Instant at;
        if (entries.isEmpty()) {
            at=Instant.now();
            body=fetch.get();
            db.update("""
                insert into highlightly_progress(batch_id,path,params,fetched_at,payload) values(?,?,?::jsonb,?,?::jsonb)
                on conflict(batch_id,path,params) do update set fetched_at=excluded.fetched_at,payload=excluded.payload
                """,batch,path,key,Timestamp.from(at),body.toString());
        } else {
            var row=entries.getFirst();
            at=((Timestamp)row.get("fetched_at")).toInstant();
            body=json.readTree((String)row.get("body"));
        }
        EvidenceTime.check(at,ttl);
        if (at.isBefore(oldest)) oldest=at;
        return body;
    }

    @Override public Instant originalTime(Instant started) { return oldest.isBefore(started)?oldest:started; }

    @Override public boolean optionalAvailable() { return origin.optionalAvailable(); }

    @Override List<JsonNode> all(String path,Map<String,?> params) {
        return cached(path,params,()->json.valueToTree(origin.all(path,params))).valueStream().toList();
    }
    @Override JsonNode get(String path,Map<String,?> params) {
        return cached(path,params,()->origin.get(path,params));
    }
}
