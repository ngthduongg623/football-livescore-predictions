package vn.football.notifications;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NotificationMetricsTest {
    @Test void boundedErrors(){
        assertEquals("gone",NotificationMetrics.error(410));
        assertEquals("rate_limit",NotificationMetrics.error(429));
        assertEquals("upstream",NotificationMetrics.error(503));
        assertEquals("rejected",NotificationMetrics.error(400));
        assertNull(NotificationMetrics.error(201));
    }
}
