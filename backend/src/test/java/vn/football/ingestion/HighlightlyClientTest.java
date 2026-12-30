package vn.football.ingestion;

import java.net.SocketTimeoutException;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class HighlightlyClientTest {
    final RestClient.Builder builder = RestClient.builder().baseUrl("https://soccer.highlightly.net");
    final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    final RequestBudget budget = mock(RequestBudget.class);
    final HighlightlyClient client = new HighlightlyClient(builder.build(), "test-key", budget, new JsonMapper(), ms -> {});
    final Map<String,Object> query = Map.of("leagueId",33973,"season",2026);

    @Test void optionalRequestRespectsReserveWithoutSpendingIt() {
        when(budget.remaining()).thenReturn(5,6);
        assertFalse(client.optionalAvailable());
        assertTrue(client.optionalAvailable());
        verify(budget,never()).reserve();
    }

    @Test void errorsAndRetries() {
        for (int code : new int[]{302,400,401,403,429,500,503}) {
            server.reset();
            int calls = code>=500 ? 3 : 1;
            for(int i=0;i<calls;i++) server.expect(header("x-rapidapi-key","test-key"))
                .andRespond(withStatus(HttpStatus.valueOf(code)).header("Location","https://example.invalid").body("test-key"));
            String expected=switch(code) {
                case 400 -> "BAD_REQUEST";
                case 401,403 -> "AUTH";
                case 429 -> "QUOTA";
                case 302 -> "INVALID_DATA";
                default -> "UPSTREAM";
            };
            assertEquals(expected,assertThrows(IllegalStateException.class,()->client.get("matches",query)).getMessage());
            server.verify();
        }
    }

    @Test void timeoutConsumesEachAttemptAndMissingKeyDoesNot() {
        var empty=new HighlightlyClient(builder.build(),"",budget,new JsonMapper(),ms->{});
        assertEquals("MISSING_KEY",assertThrows(IllegalStateException.class,()->empty.get("matches",query)).getMessage());
        for(int i=0;i<3;i++) server.expect(anything()).andRespond(withException(new SocketTimeoutException("test-key")));
        assertEquals("TIMEOUT",assertThrows(IllegalStateException.class,()->client.get("matches",query)).getMessage());
        verify(budget,times(3)).reserve();
        server.verify();
    }

    @Test void rateLimitAndRetryAfterArePersisted() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After","60").header("x-ratelimit-requests-remaining","0")
                .header("x-ratelimit-requests-limit","100"));
        assertEquals("QUOTA",assertThrows(IllegalStateException.class,()->client.get("matches",query)).getMessage());
        verify(budget).observe(eq(0),any(java.time.Instant.class));
        assertEquals(100,client.lastQuota().limit());
        assertEquals(0,client.lastQuota().remaining());
        verify(budget).reserve();
    }

    @Test void rejectsRestrictedOrMalformedPayload() {
        server.expect(anything()).andRespond(withSuccess("{\"plan\":{\"message\":\"Limited by plan\"},\"data\":[]}", MediaType.APPLICATION_JSON));
        server.expect(anything()).andRespond(withSuccess("<html>test-key",MediaType.TEXT_HTML));
        for(String reason:List.of("PLAN_RESTRICTION","INVALID_DATA"))
            assertEquals(reason,assertThrows(IllegalStateException.class,()->client.get("matches",query)).getMessage());
    }

    private void page(int offset,int returned,int total,int first,int count) {
        var ids=new ArrayList<Map<String,Object>>();
        for(int i=0;i<count;i++) ids.add(Map.of("id",first+i,"league",Map.of("id",33973,"season",2026)));
        var body=Map.of("data",ids,"pagination",Map.of("totalCount",total,"limit",100,"offset",returned));
        server.expect(queryParam("offset",String.valueOf(offset))).andExpect(queryParam("limit","100"))
            .andRespond(withSuccess(new JsonMapper().writeValueAsString(body),MediaType.APPLICATION_JSON));
    }

    @Test void allPages() {
        for(int i=0;i<340;i+=100) page(i,i,340,i+1,Math.min(100,340-i));
        assertEquals(340,client.all("matches",query).size());
        server.verify();
    }

    @Test void rejectsPageDrift() {
        for(int[] p:List.of(new int[]{100,340,100,100},new int[]{99,340,101,100},
                new int[]{100,340,101,0},new int[]{100,341,101,100})) {
            server.reset();
            page(0,0,340,1,100);
            page(100,p[0],p[1],p[2],p[3]);
            assertEquals("INVALID_DATA",assertThrows(IllegalStateException.class,()->client.all("matches",query)).getMessage());
            server.verify();
        }
    }
}
