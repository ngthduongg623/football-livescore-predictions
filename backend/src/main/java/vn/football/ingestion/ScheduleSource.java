package vn.football.ingestion;

import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.football.api.ApiExceptionHandler.Failure;

public record ScheduleSource(String provider) {
    public static ScheduleSource resolve(JdbcTemplate db, Environment environment) {
        if (environment.matchesProfiles("demo")) return new ScheduleSource("demo");
        if (environment.matchesProfiles("free")) return new ScheduleSource(FootballSource.ARCHIVE);
        var active = db.queryForList("select provider from provider_batch where status='ACTIVE'",String.class);
        if (!active.isEmpty()) {
            if (!FootballSource.HIGHLIGHTLY.equals(active.getFirst()) && !FootballSource.ARCHIVE.equals(active.getFirst()))
                throw new Failure(503);
            return new ScheduleSource(active.getFirst());
        }
        // Legacy standalone imports can predate batch creation. Real always requires an active batch.
        if (environment.matchesProfiles("real","production")
                || db.queryForObject("select exists(select from provider_batch)",Boolean.class)) throw new Failure(503);
        return new ScheduleSource(FootballSource.ARCHIVE);
    }

    public boolean highlightly() { return FootballSource.HIGHLIGHTLY.equals(provider); }

    // Match the published import, not the original owner of a migrated internal ID.
    public String published() {
        return highlightly() ? """
            exists(select from import_run i join provider_batch b using(batch_id)
                where i.id=p.import_id and b.provider=p.provider and b.status='ACTIVE')
            """ : "true";
    }

    public String league() {
        return highlightly() ? """
            exists(select from publication catalog where catalog.provider=? and catalog.scope='catalog'
                and catalog.import_id=c.schedule_import)
            """ : "l.provider=?";
    }

    public String fixture() {
        return """
            exists(select from publication pub where pub.provider=?
                and pub.scope='fixtures:'||f.season_id and pub.import_id=f.schedule_import)
            """;
    }
}
