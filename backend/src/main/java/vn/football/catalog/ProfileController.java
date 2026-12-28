package vn.football.catalog;

import org.springframework.web.bind.annotation.*;
import vn.football.api.ApiResponse;
import vn.football.api.ApiExceptionHandler.Failure;

@RestController
@RequestMapping("/api/v1")
public class ProfileController {
    private final ProfileRepository profiles;

    public ProfileController(ProfileRepository profiles) { this.profiles=profiles; }

    @GetMapping("/teams/{teamId}")
    ApiResponse<?> team(@PathVariable long teamId,@RequestParam long seasonId) {
        if (teamId<=0 || seasonId<=0) throw new Failure(400);
        return profiles.team(teamId,seasonId);
    }

    @GetMapping("/players/{playerId}")
    ApiResponse<?> player(@PathVariable long playerId,@RequestParam long seasonId,@RequestParam long teamId) {
        if (playerId<=0 || seasonId<=0 || teamId<=0) throw new Failure(400);
        return profiles.player(playerId,seasonId,teamId);
    }
}
