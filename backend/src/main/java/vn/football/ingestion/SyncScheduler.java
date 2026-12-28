package vn.football.ingestion;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.football.catalog.CatalogImporter;
import vn.football.matches.FixtureImporter;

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
        PREVIOUS_SEASON(Duration.ofDays(7));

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

    private final FootballClient client;
    private final List<Job> jobs;
    private final boolean batch;
    private final Map<Scope, Instant> next = new EnumMap<>(Scope.class);
    private Instant retryAfter = Instant.MIN;
    private boolean attempted;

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
        for (Job job : jobs) {
            if (client.remaining() <= 0) return;
            if (now.isBefore(next.getOrDefault(job.scope(), Instant.MIN))) continue;
            try {
                job.action().run();
                next.put(job.scope(), now.plus(job.scope().interval));
                log.info("Sync completed scope={} remaining={}", job.scope(), client.remaining());
            } catch (RuntimeException failure) {
                retryAfter = now.plus(Duration.ofHours(1));
                log.warn("Sync stopped scope={} type={} remaining={}", job.scope(),
                    failure.getClass().getSimpleName(), client.remaining());
                return;
            }
        }
    }
}
