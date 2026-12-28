package vn.football.simulation;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;
import vn.football.api.ApiExceptionHandler;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SimulationContractTest {
    static final String BASE = "/api/v1/simulations";
    static final String RUN = "cba19b51-43f1-4cd6-b130-a21de529ee74";
    final MockMvc mvc = MockMvcBuilders.standaloneSetup(new SimulationController(new ScenarioService(new JsonMapper())))
        .setControllerAdvice(new ApiExceptionHandler()).build();

    ResultActions snapshot(String id, String version, String run, int sec) throws Exception {
        return mvc.perform(get(BASE + "/{id}/snapshot", id).param("version",version)
            .param("runId",run).param("elapsedSeconds",String.valueOf(sec)));
    }

    @Test void replay() throws Exception {
        mvc.perform(get(BASE)).andExpect(jsonPath("$.data[0].scenarioId").value("goal-review"))
            .andExpect(jsonPath("$.meta.mode").value("SIMULATION"));
        snapshot("goal-review","1",RUN,0).andExpect(header().string("Cache-Control", containsString("no-store")))
            .andExpect(jsonPath("$.meta.runId").value(RUN)).andExpect(jsonPath("$.data", hasSize(2)))
            .andExpect(jsonPath("$.data[0].minute").value(nullValue()))
            .andExpect(jsonPath("$.data[1].status").value("HALF_TIME"));
        snapshot("goal-review","1",RUN,10).andExpect(jsonPath("$.data[0].minute").value(0));
        snapshot("goal-review","1",RUN,69).andExpect(jsonPath("$.meta.revision").value(7))
            .andExpect(jsonPath("$.data[0].score.home").value(1));
        snapshot("goal-review","1",RUN,70).andExpect(jsonPath("$.meta.revision").value(8))
            .andExpect(jsonPath("$.meta.confirmedSecond").value(70)).andExpect(jsonPath("$.data[0].minute").value(12))
            .andExpect(jsonPath("$.data[0].score.home").value(0))
            .andExpect(jsonPath("$.data[0].events[0].revoked").value(true));
        snapshot("goal-review","1",RUN,200).andExpect(jsonPath("$.meta.finished").value(true))
            .andExpect(jsonPath("$.data[1].status").value("FINISHED"));
    }

    @Test void invalidQueries() throws Exception {
        snapshot("other","1",RUN,0).andExpect(status().isNotFound());
        snapshot("goal-review","2",RUN,0).andExpect(status().isConflict());
        snapshot("goal-review","1","bad",0).andExpect(status().isBadRequest());
        for (int sec : new int[]{-1,201}) snapshot("goal-review","1",RUN,sec).andExpect(status().isBadRequest());
    }

    @Test void statisticsFollowTheConfirmedFrame() throws Exception {
        snapshot("goal-review","1",RUN,70)
            .andExpect(jsonPath("$.data[0].stats.home.shots").value(2))
            .andExpect(jsonPath("$.data[0].stats.home.shotsOnTarget").value(1))
            .andExpect(jsonPath("$.data[0].stats.away.shotsOnTarget").value(0))
            .andExpect(jsonPath("$.data[0].stats.home.possessionPct").value(nullValue()));
        snapshot("goal-review","1",RUN,200)
            .andExpect(jsonPath("$.data[0].stats.home.shotsOnTarget").value(6))
            .andExpect(jsonPath("$.data[0].stats.away.shotsOnTarget").value(3));
    }
}
