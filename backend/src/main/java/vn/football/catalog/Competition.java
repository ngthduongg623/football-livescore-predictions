package vn.football.catalog;

import java.time.*;
import java.util.Set;
import java.util.HashSet;
import java.util.StringJoiner;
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

    public record Verified(Competition league, Season season, ZoneId zone, String url,
                           Instant verifiedAt, String ranges) {}

    public static List<Verified> verify(JsonNode config, List<JsonNode> catalog) {
        int id = positive(config.path("leagueId"));
        var league = new Competition(id, config.path("name").asString(""), config.path("country").asString(""));
        var found = catalog.stream().filter(row -> row.path("id").asLong(-1)==id).toList();
        if (found.size()!=1 || SUPPORTED.stream().noneMatch(c -> c.name.equals(league.name)
                && c.country.equals(league.country))) throw new IllegalStateException("LEAGUE_MISMATCH");
        var source = found.getFirst();
        if (positive(source.path("id"))!=id || !league.name.equals(source.path("name").asString(""))
                || !league.country.equals(source.at("/country/name").asString("")))
            throw new IllegalStateException("LEAGUE_MISMATCH");
        int current = positive(config.path("current"));
        var zone = ZoneId.of(config.path("zone").asString(""));
        if (!ZoneId.getAvailableZoneIds().contains(zone.getId()) || positive(config.path("previous"))!=current-1
                || !config.path("years").isArray() || config.path("years").size()!=2)
            throw new IllegalStateException("INVALID_SEASON_PAIR");
        Set<Integer> expected = new HashSet<>(Set.of(current,current-1));
        return config.path("years").valueStream().map(row -> {
            int year = positive(row.path("year"));
            if (!expected.remove(year) || source.path("seasons").valueStream()
                    .filter(s -> s.path("season").isIntegralNumber() && s.path("season").asLong()==year).count()!=1
                    || !"OBSERVED".equals(row.path("status").asString("")) || !row.hasNonNull("endsOn")
                    || !row.hasNonNull("startsOn") || !row.path("sourceUrl").asString("").startsWith("https://")
                    || !row.path("confirmedRanges").isArray()) throw new IllegalStateException("UNVERIFIED_SEASON");
            var start = LocalDate.parse(row.path("startsOn").asString());
            var end = LocalDate.parse(row.path("endsOn").asString());
            if (start.getYear()!=year || end.isBefore(start)) throw new IllegalStateException("INVALID_DATES");
            var ranges = new StringJoiner(",", "{", "}");
            for (var range : row.path("confirmedRanges")) {
                var from = Instant.parse(range.path("from").asString());
                var to = Instant.parse(range.path("to").asString());
                if (!from.isBefore(to)) throw new IllegalStateException("INVALID_RANGE");
                ranges.add("["+from+","+to+")");
            }
            Instant verified=Instant.parse(row.path("verifiedAt").asString());
            vn.football.ingestion.EvidenceTime.check(verified,Duration.ofDays(30));
            return new Verified(league,new Season(year,start,end,year==current,row),zone,
                row.path("sourceUrl").asString(),verified,ranges.toString());
        }).toList();
    }

    private static int positive(JsonNode value) {
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.asInt()<=0)
            throw new IllegalStateException("INVALID_CATALOG_ID");
        return value.asInt();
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
