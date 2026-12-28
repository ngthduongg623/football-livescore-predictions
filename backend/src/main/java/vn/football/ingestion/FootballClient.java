package vn.football.ingestion;

import java.time.*;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import tools.jackson.databind.JsonNode;

@Component
public class FootballClient {
    private final RestClient http;
    private final String key;
    private final int dailyLimit;
    private LocalDate day = LocalDate.now(ZoneOffset.UTC);
    private int remaining;
    private Instant pausedUntil = Instant.MIN;

    @Autowired
    FootballClient(@Value("${API_FOOTBALL_KEY:}") String key,
                   @Value("${football.ingestion.daily-limit:100}") int budget) {
        this(buildClient(), key, budget);
    }

    FootballClient(RestClient http, String key, int budget) {
        this.http = http;
        this.key = key;
        this.dailyLimit = budget;
        this.remaining = budget;
    }

    private static RestClient buildClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().requestFactory(factory)
            .baseUrl("https://v3.football.api-sports.io").build();
    }

    public boolean archive() { return false; }
    public boolean hasDetails(long fixture) { return true; }

    public synchronized int remaining() {
        var today = LocalDate.now(ZoneOffset.UTC);
        if (!today.equals(day)) {
            day = today;
            remaining = dailyLimit;
        }
        return Instant.now().isBefore(pausedUntil) ? 0 : remaining;
    }

    private synchronized void reserve() {
        if (key.isBlank()) throw new IllegalStateException("MISSING_KEY");
        if (remaining() <= 0) throw new IllegalStateException("QUOTA");
        remaining--;
    }

    private synchronized void updateBudget(String header) {
        if (header != null && header.matches("[0-9]{1,9}")) remaining = Math.min(remaining, Integer.parseInt(header));
    }

    private synchronized void pause(String retryAfter) {
        pausedUntil = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        if (retryAfter == null) return;
        if (retryAfter.matches("[0-9]{1,9}")) {
            pausedUntil = Instant.now().plusSeconds(Long.parseLong(retryAfter));
            return;
        }
        try {
            pausedUntil = ZonedDateTime.parse(retryAfter, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (DateTimeException ignored) {
            // Keep the next UTC budget reset when the provider sends an invalid date.
        }
    }

    public JsonNode get(String path, Map<String, ?> parameters) {
        for (int attempt = 0; ; attempt++) {
            reserve();
            try {
                var result = http.get().uri(uri -> {
                    uri.path("/" + path);
                    parameters.forEach((name, value) -> uri.queryParam(name, value));
                    return uri.build();
                }).header("x-apisports-key", key).retrieve().toEntity(JsonNode.class);
                updateBudget(result.getHeaders().getFirst("x-ratelimit-requests-remaining"));
                JsonNode body = result.getBody();
                if (body == null || !body.has("response")) throw new IllegalStateException("INVALID_RESPONSE");
                JsonNode errors = body.path("errors");
                if ((errors.isContainer() && !errors.isEmpty()) || errors.isString() && !errors.asString().isBlank()) {
                    if (errors.has("requests") || errors.has("rateLimit")) {
                        pause(null);
                        throw new IllegalStateException("QUOTA");
                    }
                    if (errors.has("plan")) throw new IllegalStateException("PLAN_RESTRICTION");
                    throw new IllegalStateException("PROVIDER_ERROR");
                }
                if (path.equals("status")) {
                    var requests = body.at("/response/requests");
                    int limit = requests.path("limit_day").asInt(-1);
                    if (limit > 0) updateBudget(String.valueOf(Math.max(0, limit - requests.path("current").asInt())));
                }
                return body;
            } catch (HttpClientErrorException ex) {
                if (ex.getStatusCode().value() == 429) {
                    pause(ex.getResponseHeaders() == null ? null : ex.getResponseHeaders().getFirst("Retry-After"));
                    throw new IllegalStateException("QUOTA");
                }
                if (ex.getStatusCode().value() == 401 || ex.getStatusCode().value() == 403) pause(null);
                throw new IllegalStateException("ACCESS_DENIED");
            } catch (ResourceAccessException | HttpServerErrorException ex) {
                if (attempt == 3) throw new IllegalStateException("SOURCE_UNAVAILABLE");
                try {
                    Thread.sleep(500L << attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("INTERRUPTED");
                }
            } catch (RestClientException ex) {
                throw new IllegalStateException("INVALID_RESPONSE");
            }
        }
    }

    public static boolean stopsSync(RuntimeException failure) {
        return switch (String.valueOf(failure.getMessage())) {
            case "MISSING_KEY", "ACCESS_DENIED", "QUOTA", "SOURCE_UNAVAILABLE", "INTERRUPTED" -> true;
            default -> false;
        };
    }

    // Each item has its own publication. A rejected item must not block independent items.
    public static <T> void syncIndependent(FootballClient client, Iterable<T> items, Consumer<T> action) {
        RuntimeException rejected=null;
        boolean attempted=false;
        for (T item:items) {
            // Do not record a new attempt for an item we cannot even start.
            if (attempted && client.remaining()<=0) throw new IllegalStateException("QUOTA");
            attempted=true;
            try {
                action.accept(item);
            } catch (RuntimeException failure) {
                if (stopsSync(failure) || client.remaining()<=0) throw failure;
                rejected=failure;
            }
        }
        if (rejected!=null) throw rejected;
    }

    public void forEachPage(String path, Map<String, ?> params, Consumer<JsonNode> accept) {
        var query = new java.util.HashMap<String,Object>(params);
        int total = 1;
        for (int page = 1; page <= total; page++) {
            query.put("page", page);
            var body = get(path, query);
            int reported = body.at("/paging/total").asInt();
            if (reported < 1 || body.at("/paging/current").asInt() != page || page > 1 && reported != total) {
                throw new IllegalStateException("INCOMPLETE_PAGES");
            }
            total = reported;
            accept.accept(body);
        }
    }
}
