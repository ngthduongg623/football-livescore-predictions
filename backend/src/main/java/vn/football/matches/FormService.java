package vn.football.matches;

import java.time.Instant;
import java.util.*;
import vn.football.matches.ScheduleRepository.Match;

public final class FormService {
    private FormService() {}

    public record Game(Match match, Instant finishedAt) {
        Instant time() { return finishedAt == null ? match.kickoffAt() : finishedAt; }
    }
    public record Result(Match match, String outcome) {}
    public record Form(List<Result> matches, int played, int won, int drawn, int lost) {}

    public static Form calculate(String team, List<Game> games) {
        var matches = games.stream().filter(g -> "FINISHED".equals(g.match.status()))
            .filter(g -> team.equals(g.match.home().id()) || team.equals(g.match.away().id()))
            .sorted(Comparator.comparing(Game::time, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(g -> Long.valueOf(g.match.id()), Comparator.reverseOrder()))
            .limit(5).map(g -> result(team,g.match)).toList();
        int won=0, drawn=0;
        for (var m : matches) {
            if ("W".equals(m.outcome)) won++;
            if ("D".equals(m.outcome)) drawn++;
        }
        return new Form(matches,matches.size(),won,drawn,matches.size()-won-drawn);
    }

    private static Result result(String team, Match match) {
        var score = match.penalties()==null ? match.score() : match.penalties();
        if (match.score()==null || (match.penalties()!=null && score.home()==score.away()))
            throw new IllegalStateException("INVALID_FINAL_SCORE");
        int difference = score.home()-score.away();
        if (team.equals(match.away().id())) difference = -difference;
        return new Result(match,difference==0 ? "D" : difference>0 ? "W" : "L");
    }
}
