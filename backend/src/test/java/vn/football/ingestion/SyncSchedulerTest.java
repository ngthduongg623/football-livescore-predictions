package vn.football.ingestion;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Profiles;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SyncSchedulerTest {
    @Test void progressAcrossBudgetsAndIsolateLocalErrors() {
        var client=mock(FootballClient.class);
        var budget=new java.util.concurrent.atomic.AtomicInteger();
        when(client.remaining()).thenAnswer(call->budget.get());
        var seen=new ArrayList<String>();
        var jobs=List.of(SyncScheduler.Scope.CATALOG,SyncScheduler.Scope.PLAYERS,
            SyncScheduler.Scope.PREVIOUS_PLAYERS,SyncScheduler.Scope.MATCH_DETAILS).stream()
            .map(scope->new SyncScheduler.Job(scope,()->{
                int cost=scope==SyncScheduler.Scope.MATCH_DETAILS ? 2 : 1;
                assertTrue(budget.addAndGet(-cost)>=0);
                seen.add(scope.name());
                if(scope==SyncScheduler.Scope.PLAYERS) throw new IllegalStateException("INVALID_STAT");
            })).toList();
        var sync=new SyncScheduler(client,jobs,false);
        for(int day=0;day<3;day++) {
            budget.set(2);
            sync.runDue(Instant.EPOCH.plus(Duration.ofDays(day)));
        }
        assertEquals(List.of("CATALOG","PLAYERS","PREVIOUS_PLAYERS","MATCH_DETAILS"),seen);
        seen.clear();
        budget.set(5);
        new SyncScheduler(client,jobs,true).runDue(Instant.EPOCH);
        assertTrue(seen.contains("MATCH_DETAILS"));
    }

    @Test void accessFailureSuspendsOtherJobs() {
        var client=mock(FootballClient.class);
        when(client.remaining()).thenReturn(5);
        var blocked=new SyncScheduler.Job(SyncScheduler.Scope.CATALOG,()->{throw new IllegalStateException("ACCESS_DENIED");});
        var later=new SyncScheduler.Job(SyncScheduler.Scope.PLAYERS,()->fail("access denied"));
        new SyncScheduler(client,List.of(blocked,later),false).runDue(Instant.EPOCH);
    }

    @Test
    void realAndProbeCannotStartTheArchiveScheduler() {
        assertFalse(SyncScheduler.class.isAnnotationPresent(org.springframework.stereotype.Component.class));
        var profiles=Profiles.of(ArchiveClient.class.getAnnotation(Profile.class).value());
        assertTrue(profiles.matches(Set.of("free")::contains));
        for (var disabled : List.of("demo","real","probe"))
            assertFalse(profiles.matches(Set.of("free",disabled)::contains));

        var env=new org.springframework.mock.env.MockEnvironment();
        env.setActiveProfiles("real");
        var guard=new RealSyncGuard(env,mock(org.springframework.jdbc.core.JdbcTemplate.class),
            mock(org.springframework.transaction.PlatformTransactionManager.class),new tools.jackson.databind.json.JsonMapper(),
            mock(SyncScheduler.Real.class));
        assertDoesNotThrow(()->guard.run(null));
        env.setProperty("football.ingestion.enabled","true");
        for(var id:List.of("", "broken")) {
            env.setProperty("football.coverage.run-id",id);
            assertEquals("COVERAGE_RUN_ID_REQUIRED",assertThrows(IllegalStateException.class,
                ()->guard.run(null)).getMessage());
        }
        env.setProperty("football.coverage.run-id",UUID.randomUUID().toString());
        assertThrows(IllegalStateException.class,()->guard.run(null));
        env.setActiveProfiles("real","production");
        assertEquals("READ_ONLY_PRODUCTION",assertThrows(IllegalStateException.class,()->guard.run(null)).getMessage());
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
