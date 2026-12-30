package vn.football.ingestion;

import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Shared boundaries for child imports. Never mix staged responses across catalog generations. */
@Service
@Profile("real & !demo & !free & !probe & !coverage")
public record HighlightlyImport(JdbcTemplate db, ImportPublisher publisher, ProviderIdentity ids,
                                HighlightlyClient api, JsonMapper json) {
    public record Season(long id,long league,int year,long catalog,UUID batch) {}

    public Season season(long id,boolean lock) {
        return db.query("""
            select s.id,l.external_id,s.start_year,s.schedule_import,b.batch_id
            from season s join league_source l on l.internal_id=s.league_id and l.provider='highlightly'
            join publication p on p.import_id=s.schedule_import and p.provider=l.provider and p.scope='catalog'
            join import_run r on r.id=p.import_id join provider_batch b on b.batch_id=r.batch_id
            where (b.status='ACTIVE' or (b.status='PREPARING' and starts_with(current_schema(),'hly_stage_'))) and b.provider=p.provider and s.id=?
            """+(lock?" for share of b,s":""),(rs,n)->new Season(rs.getLong(1),rs.getLong(2),rs.getInt(3),
                rs.getLong(4),rs.getObject(5,UUID.class)),id).stream().findFirst()
            .orElseThrow(()->new IllegalStateException("INACTIVE_SEASON"));
    }

    public void check(Season scope) {
        if (!scope.equals(season(scope.id(),true))) throw new IllegalStateException("BATCH_CHANGED");
    }

    public long begin(String scope,Season season) {
        long run=publisher.begin(scope);
        db.update("update import_run set batch_id=? where id=?",season.batch(),run);
        return run;
    }

    public JsonNode get(String path) { return api.get(path,Map.of()); }
    public JsonNode one(String path,long expected) {
        var response=get(path);
        if (!response.isArray() || response.size()!=1 || id(response.get(0).path("id"))!=expected)
            throw new IllegalStateException("WRONG_ID");
        return response.get(0);
    }
    public JsonNode standings(Season season) {
        return api.get("standings",Map.of("leagueId",season.league(),"season",season.year()));
    }
    public List<JsonNode> candidates(String name) {
        return api.all("players",Map.of("name",name));
    }

    public static long id(JsonNode value) {
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.asLong()<=0)
            throw new IllegalStateException("INVALID_ID");
        return value.asLong();
    }

    public static int count(JsonNode value) {
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.asInt()<0)
            throw new IllegalStateException("INVALID_COUNT");
        return value.asInt();
    }

    public Long player(long external,String name,String evidence) {
        if (external<=0 || name==null || name.isBlank()) throw new IllegalStateException("INVALID_PLAYER");
        var existing=ids.internal(ProviderIdentity.Kind.PLAYER,"highlightly",external);
        if (existing!=null) return existing;
        long internal=db.queryForObject("""
            insert into player(provider,external_id,name) values('highlightly',?,?)
            on conflict(provider,external_id) do update set name=player.name returning id
            """,Long.class,external,name);
        ids.bind(ProviderIdentity.Kind.PLAYER,"highlightly",external,internal,evidence);
        return internal;
    }
}
