package vn.football.matches;

import org.springframework.web.bind.annotation.*;
import vn.football.api.ApiExceptionHandler.Failure;
import vn.football.api.ApiResponse;

@RestController
public class MatchDetailController {
    private final MatchDetailRepository repository;

    public MatchDetailController(MatchDetailRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/api/v1/matches/{matchId}")
    public ApiResponse<MatchDetailRepository.Detail> detail(@PathVariable long matchId) {
        if (matchId<=0) throw new Failure(400);
        return repository.read(matchId);
    }
}
