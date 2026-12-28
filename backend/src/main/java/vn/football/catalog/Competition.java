package vn.football.catalog;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import vn.football.ingestion.FootballClient;

public record Competition(int id, String name, String country) {
    public static final List<Competition> SUPPORTED = List.of(
        new Competition(39, "Premier League", "England"),
        new Competition(140, "La Liga", "Spain"),
        new Competition(135, "Serie A", "Italy"),
        new Competition(78, "Bundesliga", "Germany"),
        new Competition(61, "Ligue 1", "France"));

    public record Season(int year, LocalDate start, LocalDate end, boolean current, JsonNode coverage) {
        public String label() {
            return year + "/" + end.getYear();
        }
    }

    public List<Season> seasons(FootballClient client) {
        var league = client.get("leagues", Map.of("id", id)).path("response").valueStream()
            .filter(row -> row.at("/league/id").asInt() == id && name.equals(row.at("/league/name").asString())
                && country.equals(row.at("/country/name").asString()))
            .findFirst().orElseThrow(() -> new IllegalStateException("LEAGUE_MISMATCH"));
        var seasons = league.path("seasons").valueStream().toList();
        if (client.archive()) {
            return List.of(2024,2023).stream().map(year->{
                var s=parse(seasons.stream().filter(x->x.path("year").asInt()==year)
                    .findFirst().orElseThrow(()->new IllegalStateException("NO_ARCHIVE_SEASON")));
                return new Season(year,s.start(),s.end(),year==2024,s.coverage());
            }).toList();
        }
        var current = seasons.stream().filter(row -> row.path("current").asBoolean()).toList();
        if (current.size() != 1) throw new IllegalStateException("NO_CURRENT_SEASON");
        var latest = parse(current.getFirst());
        var previous = seasons.stream().filter(row -> row.path("year").asInt() == latest.year() - 1)
            .findFirst().orElseThrow(() -> new IllegalStateException("NO_PREVIOUS_SEASON"));
        return List.of(latest, parse(previous));
    }

    private static Season parse(JsonNode source) {
        int year = source.path("year").asInt();
        var start = LocalDate.parse(source.path("start").asString());
        var end = LocalDate.parse(source.path("end").asString());
        if (start.getYear() != year || end.isBefore(start)) throw new IllegalStateException("INVALID_DATES");
        return new Season(year, start, end, source.path("current").asBoolean(), source.path("coverage"));
    }
}
