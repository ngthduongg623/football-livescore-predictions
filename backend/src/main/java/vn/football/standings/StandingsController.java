package vn.football.standings;

import org.springframework.web.bind.annotation.*;
import vn.football.api.ApiExceptionHandler.Failure;
import vn.football.api.ApiResponse;

@RestController
public class StandingsController {
    private final StandingsRepository repository;

    public StandingsController(StandingsRepository repository) {
        this.repository=repository;
    }

    @GetMapping("/api/v1/leagues/{leagueId}/standings")
    ApiResponse<StandingsRepository.Table> standings(@PathVariable long leagueId, @RequestParam long seasonId,
                                                    @RequestParam(required=false) Long stageId) {
        if (leagueId<=0 || seasonId<=0 || stageId!=null && stageId<=0) throw new Failure(400);
        return repository.read(leagueId,seasonId,stageId);
    }
}
