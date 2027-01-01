package vn.football.ingestion;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HighlightlySchedulerTest {
    @Test void liveCadence() {
        var last=Map.of("live:1",Instant.EPOCH,"events:2",Instant.EPOCH);
        assertTrue(SyncScheduler.due(Clock.fixed(Instant.ofEpochSecond(59),ZoneOffset.UTC),last,null).isEmpty());
        assertEquals(List.of("live:1","events:2"),SyncScheduler.due(Clock.fixed(Instant.ofEpochSecond(60),ZoneOffset.UTC),last,null));
    }

    @Test void restartRotationAndRetry() {
        var start=Instant.parse("2026-12-30T00:00:00Z");
        var last=new HashMap<String,Instant>();
        for(var key:List.of("catalog","previous:2","current:1","missing:7","players:1","players:2"))
            last.put(key,start);
        assertTrue(SyncScheduler.due(Clock.fixed(start.plusSeconds(21599),ZoneOffset.UTC),last,null).isEmpty());
        assertEquals(List.of("missing:7"),SyncScheduler.due(Clock.fixed(start.plusSeconds(21600),ZoneOffset.UTC),last,null));
        var tomorrow=Clock.fixed(start.plus(Duration.ofDays(1)),ZoneOffset.UTC);
        assertEquals(List.of("players:2","current:1","players:1","missing:7"),
            SyncScheduler.due(tomorrow,new HashMap<>(last),"players:2"));
        last.put("players:1",tomorrow.instant());
        assertTrue(SyncScheduler.due(Clock.fixed(start.plus(Duration.ofDays(7)),ZoneOffset.UTC),last,null)
            .containsAll(List.of("catalog","previous:2")));
        assertEquals(1,SyncScheduler.cost("detail:23"));
        var backlog=new HashMap<String,Instant>();
        for(int i=0;i<400;i++) backlog.put("detail:"+i,Instant.EPOCH);
        backlog.put("players:1",start);
        assertEquals("players:1",SyncScheduler.due(tomorrow,backlog,null).getFirst());
        assertEquals("detail:42",SyncScheduler.due(tomorrow,backlog,"detail:42").getFirst());
    }
}
