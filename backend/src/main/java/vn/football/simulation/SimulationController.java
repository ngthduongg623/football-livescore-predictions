package vn.football.simulation;

import java.util.Map;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/simulations")
public class SimulationController {
    private final ScenarioService service;

    public SimulationController(ScenarioService service) {
        this.service = service;
    }

    @GetMapping
    Map<String,Object> list() {
        return service.list();
    }

    @GetMapping("/{scenarioId}/snapshot")
    ResponseEntity<Map<String,Object>> snapshot(@PathVariable String scenarioId, @RequestParam String version,
            @RequestParam String runId, @RequestParam int elapsedSeconds) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(service.snapshot(scenarioId,version,runId,elapsedSeconds));
    }
}
