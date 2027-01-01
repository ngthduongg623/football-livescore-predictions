package vn.football.ingestion;

import java.net.http.HttpClient;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
@Profile("(real | probe | coverage) & !free & !demo")
public class HighlightlyClient {
    private final RestClient http;
    private final String key;
    private final RequestBudget budget;
    private final JsonMapper json;
    private final LongConsumer sleep;
    record QuotaReading(Integer limit,Integer remaining,Instant observedAt) {}
    private volatile QuotaReading lastQuota;
    QuotaReading lastQuota() { return lastQuota; }

    @Autowired
    @SuppressWarnings("unused")
    HighlightlyClient(@Value("${HIGHLIGHTLY_API_KEY:}") String key,RequestBudget budget,JsonMapper json) {
        this(build(),key,budget,json,ms -> {
            try { Thread.sleep(ms); }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("INTERRUPTED");
            }
        });
    }

    HighlightlyClient(RestClient http,String key,RequestBudget budget,JsonMapper json,LongConsumer sleep) {
        this.http=http;
        this.key=key.strip();
        this.budget=budget;
        this.json=json;
        this.sleep=sleep;
    }

    private static RestClient build() {
        var client=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(5)).build();
        var factory=new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().requestFactory(factory).baseUrl("https://soccer.highlightly.net").build();
    }

    private static Instant retryAt(String value) {
        if(value==null) return null;
        if(value.matches("[0-9]{1,9}")) return Instant.now().plusSeconds(Long.parseLong(value));
        try {return ZonedDateTime.parse(value,DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();}
        catch(DateTimeException ignored){return null;}
    }

    private record Response(int code,byte[] body,Instant retryAfter) {}

    public Instant originalTime(Instant started) { return started; }

    public boolean optionalAvailable() { return budget==null || budget.remaining()>5; }

    JsonNode get(String path,Map<String,?> query) {
        if(key.isBlank()) throw new IllegalStateException("MISSING_KEY");
        if(!path.matches("(matches|players|leagues|standings|statistics|lineups)(/[0-9]+)?(/statistics)?"))
            throw invalid();
        for(int attempt=0;;attempt++) {
            budget.reserve();
            try {
                Response r=http.get().uri(u -> {
                    u.path("/"+path);
                    query.forEach((k,v)->u.queryParam(k,v));
                    return u.build();
                }).header("x-rapidapi-key",key).exchange((request,response)->{
                    int code=response.getStatusCode().value();
                    var headers=response.getHeaders();
                    String left=headers.getFirst("x-ratelimit-requests-remaining");
                    Integer remaining=left!=null && left.matches("[0-9]{1,9}") ? Integer.valueOf(left) : null;
                    String cap=headers.getFirst("x-ratelimit-requests-limit");
                    Integer limit=cap!=null && cap.matches("[0-9]{1,9}") ? Integer.valueOf(cap) : null;
                    if (remaining!=null || limit!=null) lastQuota=new QuotaReading(limit,remaining,Instant.now());
                    Instant retry=retryAt(headers.getFirst(HttpHeaders.RETRY_AFTER));
                    if(code==429 && retry==null) retry=Instant.now().plus(Duration.ofHours(24));
                    budget.observe(remaining,retry);
                    return new Response(code,code==200 ? response.getBody().readAllBytes() : null,retry);
                });
                if(r.code==200) return parse(r.body);
                if(r.code<500 || attempt>=2 || r.retryAfter!=null) {
                    throw new IllegalStateException(switch(r.code) {
                        case 400 -> "BAD_REQUEST";
                        case 401,403 -> "AUTH";
                        case 429 -> "QUOTA";
                        default -> r.code>=500 ? "UPSTREAM" : "INVALID_DATA";
                    });
                }
            } catch(ResourceAccessException e) {
                if(attempt>=2) throw new IllegalStateException("TIMEOUT");
            } catch(RestClientException e) {
                throw new IllegalStateException("UPSTREAM");
            }
            sleep.accept(500L<<attempt);
        }
    }

    private JsonNode parse(byte[] body) {
        JsonNode root;
        try { root=json.readTree(body); }
        catch(RuntimeException badJson){ throw invalid(); }
        if(root==null || !(root.isArray() || root.isObject())) throw invalid();
        if(root.has("plan") && !"All data available with current plan.".equals(root.at("/plan/message").asString("")))
            throw new IllegalStateException("PLAN_RESTRICTION");
        if(root.has("error") || root.has("errors") || root.has("statusCode")) throw invalid();
        return root;
    }

    static IllegalStateException invalid(){ return new IllegalStateException("INVALID_DATA"); }

    List<JsonNode> all(String path,Map<String,?> query) {
        var rows=new ArrayList<JsonNode>();
        var ids=new HashSet<Long>();
        int total=-1;
        do {
            var params=new LinkedHashMap<String,Object>(query);
            params.put("offset",rows.size());
            params.put("limit",100);
            var root=get(path,params);
            var page=root.path("pagination");
            var data=root.path("data");
            int count=page.path("totalCount").asInt(-1);
            if(!page.path("offset").isIntegralNumber() || !page.path("totalCount").isIntegralNumber()
                    || !page.path("limit").isIntegralNumber() || !data.isArray() || page.path("offset").asInt(-1)!=rows.size()
                    || page.path("limit").asInt(-1)!=100 || data.size()>100
                    || count<0 || (total>=0 && count!=total)
                    || rows.size()+data.size()>count || (data.isEmpty() && rows.size()<count)) throw invalid();
            total=count;
            for(var item:data) {
                long id=item.path("id").asLong(-1);
                if(id<=0 || !ids.add(id)) throw invalid();
                if(path.equals("matches")) {
                    if(query.containsKey("leagueId") && item.at("/league/id").asLong(-1)!=Long.parseLong(query.get("leagueId").toString())) throw invalid();
                    if(query.containsKey("season") && item.at("/league/season").asInt(-1)!=Integer.parseInt(query.get("season").toString())) throw invalid();
                }
                rows.add(item);
            }
        } while(rows.size()<total);
        return List.copyOf(rows);
    }
}
