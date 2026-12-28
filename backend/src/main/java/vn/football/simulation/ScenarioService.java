package vn.football.simulation;

import java.io.IOException;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.football.api.ApiExceptionHandler.Failure;

@Service
public class ScenarioService {
    record Ref(String id, String name) {}
    record Teams(String id, Ref league, String seasonId, String stageId, String round, Ref home, Ref away,
                 String kickoffAt, String scheduledDate, Object penalties) {}
    record Score(int home, int away) {}
    record Event(String id, String period, int minute, int addedMinute, String kind, String teamId,
                 Ref player, Ref relatedPlayer, boolean revoked) {}
    record State(String id, Integer minute, String status, Score score, List<Event> events, Comparison stats) {}
    record Comparison(Stats home, Stats away) {}
    record Frame(int second, int revision, List<State> states) {}
    record Scenario(String scenarioId, String version, String name, int durationSeconds,
                    List<Teams> matches, List<Frame> frames) {}
    record Stats(Integer possessionPct, Integer shots, Integer shotsOnTarget, Integer corners,
                 Integer yellowCards, Integer redCards) {}

    private final Scenario scenario;
    private final JsonMapper json;

    public ScenarioService(JsonMapper json) {
        this.json = json;
        try (var stream = new ClassPathResource("scenarios/goal-review.json").getInputStream()) {
            scenario = json.readValue(stream, Scenario.class);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    Map<String,Object> list() {
        var item = Map.of("scenarioId",scenario.scenarioId(),"version",scenario.version(),
            "name",scenario.name(),"durationSeconds",scenario.durationSeconds());
        return Map.of("data", List.of(item), "meta", Map.of("mode","SIMULATION"));
    }

    Map<String,Object> snapshot(String id, String version, String run, int elapsed) {
        if (!scenario.scenarioId().equals(id)) throw new Failure(404);
        if (elapsed < 0 || elapsed > scenario.durationSeconds() || version.isBlank()) throw new Failure(400);
        try {
            if (!UUID.fromString(run).toString().equalsIgnoreCase(run)) throw new Failure(400);
        } catch (IllegalArgumentException e) {
            throw new Failure(400);
        }
        if (!scenario.version().equals(version)) throw new Failure(409);
        Frame frame = scenario.frames().stream().filter(f -> f.second() <= elapsed)
            .max(Comparator.comparingInt(Frame::second)).orElseThrow();
        var meta = Map.of("mode","SIMULATION","scenarioId",id,"version",version,"runId",run,
            "revision",frame.revision(),"confirmedSecond",frame.second(),"finished",elapsed == scenario.durationSeconds());
        var unknown = new Stats(null,null,null,null,null,null);
        var data = scenario.matches().stream().map(match -> {
            State state = frame.states().stream().filter(s -> s.id().equals(match.id())).findFirst().orElseThrow();
            var detail = json.convertValue(match, ObjectNode.class);
            detail.setAll(json.convertValue(state, ObjectNode.class));
            if (state.stats() == null) detail.set("stats",json.valueToTree(new Comparison(unknown,unknown)));
            return detail;
        }).toList();
        return Map.of("meta",meta,"data",data);
    }
}
