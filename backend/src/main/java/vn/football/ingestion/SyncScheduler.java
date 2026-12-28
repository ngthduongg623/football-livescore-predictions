package vn.football.ingestion;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.football.catalog.CatalogImporter;
import vn.football.catalog.PlayerImporter;
import vn.football.matches.FixtureImporter;
import vn.football.matches.MatchDetailImporter;
import vn.football.standings.StandingsImporter;

@Component
@EnableScheduling
@Profile("real & !demo & !coverage")
@ConditionalOnProperty(name = "football.ingestion.enabled", havingValue = "true")
public class SyncScheduler {
    private static final Logger log = LoggerFactory.getLogger(SyncScheduler.class);
    // Declaration order is the dependency order for a sync cycle.
    public enum Scope {
        CATALOG(Duration.ofDays(1)),
        FIXTURES(Duration.ofHours(1)),
        STANDINGS(Duration.ofHours(1)),
        PLAYERS(Duration.ofDays(1)),
        MISSING_DETAILS(Duration.ofHours(6)),
        RECONCILE(Duration.ofDays(1)),
        PREVIOUS_SEASON(Duration.ofDays(7)),
        PREVIOUS_STANDINGS(Duration.ofDays(7)),
        PREVIOUS_PLAYERS(Duration.ofDays(7)),
        MATCH_DETAILS(Duration.ofHours(1));

        private final Duration interval;

        Scope(Duration interval) {
            this.interval = interval;
        }
    }

    public record Job(Scope scope, Runnable action) {}

    @Bean
    static Job catalogSync(CatalogImporter catalog) {
        return new Job(Scope.CATALOG, catalog::refresh);
    }

    @Bean
    static Job currentFixtures(FixtureImporter importer) {
        return new Job(Scope.FIXTURES, () -> importer.refresh(true));
    }

    @Bean
    static Job previousFixtures(FixtureImporter importer) {
        return new Job(Scope.PREVIOUS_SEASON, () -> importer.refresh(false));
    }

    @Bean
    static Job matchDetails(MatchDetailImporter importer) {
        return new Job(Scope.MATCH_DETAILS, importer::refresh);
    }

    @Bean
    static Job currentStandings(StandingsImporter importer) {
        return new Job(Scope.STANDINGS, () -> importer.refresh(true));
    }

    @Bean
    static Job previousStandings(StandingsImporter importer) {
        return new Job(Scope.PREVIOUS_STANDINGS, () -> importer.refresh(false));
    }

    @Bean
    static Job players(PlayerImporter importer) {
        return new Job(Scope.PLAYERS, () -> importer.refresh(true));
    }

    @Bean
    static Job previousPlayers(PlayerImporter importer) {
        return new Job(Scope.PREVIOUS_PLAYERS, () -> importer.refresh(false));
    }

    private final FootballClient client;
    private final List<Job> jobs;
    private final boolean batch;
    private final Map<Scope, Instant> next = new EnumMap<>(Scope.class);
    private Instant retryAfter = Instant.MIN;
    private boolean attempted;
    private int cursor;
    private JdbcTemplate db;

    @Autowired
    void restoreCursor(JdbcTemplate jdbc) {
        db=jdbc;
        var saved=db.queryForList("select next_scope from sync_cursor where provider=?",
            String.class,ImportPublisher.PROVIDER);
        for (int i=0;i<jobs.size();i++) {
            if (saved.contains(jobs.get(i).scope().name())) cursor=i;
        }
    }

    private void resumeAt(int index) {
        cursor=index%jobs.size();
        if (db!=null) db.update("""
            insert into sync_cursor(provider,next_scope) values(?,?)
            on conflict(provider) do update set next_scope=excluded.next_scope
            """,ImportPublisher.PROVIDER,jobs.get(cursor).scope().name());
    }

    public SyncScheduler(FootballClient client, List<Job> jobs,
                         @Value("${football.ingestion.batch:false}") boolean batch) {
        this.client = client;
        this.jobs = jobs.stream().sorted(Comparator.comparing(Job::scope)).toList();
        this.batch = batch;
    }

    @Scheduled(fixedDelay = 60000)
    public void tick() {
        runDue(Instant.now());
    }

    synchronized void runDue(Instant now) {
        if ((batch && attempted) || now.isBefore(retryAfter)) return;
        attempted = true;
        if (jobs.isEmpty() || client.remaining()<=0) return;
        int start=cursor;
        for (int offset=0;offset<jobs.size();offset++) {
            int index=(start+offset)%jobs.size();
            Job job=jobs.get(index);
            if (now.isBefore(next.getOrDefault(job.scope(), Instant.MIN))) continue;
            if (client.remaining()<=0 || (job.scope()==Scope.MATCH_DETAILS && client.remaining()<2)) {
                resumeAt(index);
                return;
            }
            try {
                job.action().run();
                next.put(job.scope(), now.plus(job.scope().interval));
                log.info("Sync completed scope={} remaining={}", job.scope(), client.remaining());
            } catch (RuntimeException failure) {
                log.warn("Sync failed scope={} type={} remaining={}", job.scope(),
                    failure.getClass().getSimpleName(), client.remaining());
                var retry=now.plus(Duration.ofHours(1));
                // A local rejection on the last request also stops this batch, but only
                // a provider quota interruption preserves the season's turn in PlayerImporter.
                boolean quota="QUOTA".equals(failure.getMessage());
                boolean exhausted=quota || client.remaining()<=0;
                if (exhausted || FootballClient.stopsSync(failure)) {
                    retryAfter=retry;
                    resumeAt(exhausted && job.scope()!=Scope.CATALOG ? index+1 : index);
                    return;
                }
                next.put(job.scope(),retry);
            }
        }
        if (cursor!=0) resumeAt(0);
    }
}
