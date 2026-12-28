package vn.football.ingestion;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Profiles;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SyncSchedulerTest {
    @Test
    void realOnly() {
        var profiles = Profiles.of(SyncScheduler.class.getAnnotation(Profile.class).value());
        assertTrue(profiles.matches(Set.of("local","real")::contains));
        for (var disabled : List.of("demo", "coverage")) {
            assertFalse(profiles.matches(Set.of("real", disabled)::contains));
        }
    }

    @Test
    void budgetOrderAndIntervals() {
        var client = mock(FootballClient.class);
        var results = new ArrayList<String>();
        var catalog = new SyncScheduler.Job(SyncScheduler.Scope.CATALOG, () -> results.add("catalog"));
        var matches = new SyncScheduler.Job(SyncScheduler.Scope.FIXTURES, () -> results.add("matches"));
        var sync = new SyncScheduler(client, List.of(matches, catalog), false);
        sync.runDue(Instant.EPOCH);
        assertTrue(results.isEmpty());
        when(client.remaining()).thenReturn(100);
        sync.runDue(Instant.EPOCH);
        sync.runDue(Instant.EPOCH.plusSeconds(3600));
        assertEquals(List.of("catalog","matches","matches"), results);
        sync.runDue(Instant.EPOCH.plus(Duration.ofDays(1)));
        assertEquals(5, results.size());
        var batch = new SyncScheduler(client, List.of(catalog), true);
        batch.runDue(Instant.EPOCH);
        batch.runDue(Instant.EPOCH.plus(Duration.ofDays(2)));
        assertEquals(6, results.size());
    }
}
