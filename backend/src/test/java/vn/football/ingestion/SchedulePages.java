package vn.football.ingestion;

import java.util.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Exercise the production pagination loop with one recorded item per response. */
public final class SchedulePages extends HighlightlyClient {
    private final Map<String,Map<Map<String,?>,List<JsonNode>>> endpoints = new HashMap<>();
    private final JsonMapper mapper = new JsonMapper();

    public SchedulePages() {
        super(null,"offline",null,new JsonMapper(),ms -> {});
    }

    public void add(String path, Map<String,?> filters, List<JsonNode> rows) {
        endpoints.computeIfAbsent(path,k -> new HashMap<>()).put(filters,rows);
    }

    public final Map<String,java.util.function.Supplier<JsonNode>> responses = new HashMap<>();
    public void respond(String path, JsonNode body) { responses.put(path,()->body); }

    @Override JsonNode get(String path, Map<String,?> params) {
        if (responses.containsKey(path)) return responses.get(path).get();
        var filters = new HashMap<String,Object>(params);
        int offset = (Integer)filters.remove("offset");
        var limit = filters.remove("limit");
        if (filters.get("leagueId") instanceof Number league)
            filters.put("leagueId",league.intValue());
        var rows = endpoints.get(path).get(filters);
        return mapper.valueToTree(Map.of("pagination",Map.of("offset",offset,"limit",limit,"totalCount",rows.size()),
            "data",rows.subList(offset,Math.min(offset+1,rows.size()))));
    }
}
