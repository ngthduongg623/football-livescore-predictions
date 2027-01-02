package vn.football.catalog;

import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import vn.football.ingestion.HighlightlyImport;
import static vn.football.ingestion.HighlightlyImport.id;

@Service
@Profile("real & !demo & !free & !probe & !coverage")
public record HighlightlyRoster(HighlightlyImport input) {
    record Club(String league,String label) {}
    record Registration(long team,Club alias,String evidence,Set<Long> players) {}
    record Plan(Instant through,Map<Long,Registration> teams,SortedSet<Long> players) {}

    // Discovery is deliberately separate from admission. Names and matchday lists prove no registration.
    public Set<Long> candidates(String name,List<Long> matchIds) {
        var result=new HashSet<Long>();
        if (name!=null && !name.isBlank())
            for (var player:input.candidates(name.strip())) result.add(id(player.path("id")));
        for (long match:matchIds) {
            if (match<=0) throw new IllegalStateException("INVALID_MATCH");
            var lineups=input.get("lineups/"+match);
            if (!lineups.isArray() && !lineups.isObject()) throw new IllegalStateException("INVALID_LINEUP");
            collect(lineups,result);
        }
        return Set.copyOf(result);
    }

    public static Set<Long> lineupIds(JsonNode side) {
        var result=new TreeSet<Long>();
        collect(side,result);
        return result;
    }

    private static void collect(JsonNode node,Set<Long> result) {
        for(var line:node.path("initialLineup"))
            for(var player:line) if(player.hasNonNull("id")) result.add(id(player.path("id")));
        for(var player:node.path("substitutes"))
            if(player.hasNonNull("id")) result.add(id(player.path("id")));
        if (node.hasNonNull("playerId")) result.add(id(node.path("playerId")));
        if (node.path("player").hasNonNull("id")) result.add(id(node.at("/player/id")));
        if (node.isObject() || node.isArray()) for (var child:node) collect(child,result);
    }

    static String text(JsonNode row,String field) {
        var value=row.path(field);
        if (!value.isString() || value.asString().isBlank()) throw new IllegalStateException("MISSING_"+field);
        return value.asString().strip();
    }

    Plan verify(HighlightlyImport.Season season,JsonNode proof) {
        var plan=validateDocument(season.league(),season.year(),proof,ttl(season));
        if (!plan.teams().keySet().equals(input.publisher().activeTeamIds(season.id())))
            throw new IllegalStateException("INCOMPLETE_ROSTER");
        return plan;
    }

    /** Reject incomplete inputs before spending requests. Exact participant IDs are checked on import. */
    public static void preflight(long league,int year,JsonNode proof,Duration age) {
        var plan=validateDocument(league,year,proof,age);
        int minimum=league==67162 || league==52695?18:20;
        if (plan.teams().size()<minimum) throw new IllegalStateException("INCOMPLETE_ROSTER");
    }

    /** Each team's notice count includes the opening list (index zero), followed by every supplement. */
    private static Plan validateDocument(long league,int year,JsonNode proof,Duration age) {
        if (proof.has("mode") || id(proof.path("leagueId"))!=league || id(proof.path("year"))!=year
                || !proof.path("teams").isArray()) throw new IllegalStateException("WRONG_REGISTRATION");
        var through=Instant.parse(text(proof,"through"));
        vn.football.ingestion.EvidenceTime.check(through,age);
        var registrations=new TreeMap<Long,Registration>();
        var players=new TreeSet<Long>();
        var aliases=new HashSet<Club>();
        var links=new HashMap<String,Long>();
        var reverse=new HashMap<Long,String>();
        for (var team:proof.path("teams")) {
            long key=id(team.path("teamId"));
            var club=new Club(text(team,"league"),text(team,"club"));
            var notices=team.path("notices");
            if (!aliases.add(club) || registrations.containsKey(key) || !notices.isArray()
                    || id(team.path("noticeCount"))!=notices.size()) throw new IllegalStateException("INCOMPLETE_REGISTRATION");
            var members=new TreeSet<Long>();
            int expected=0;
            LocalDate previous=null;
            for (var notice:notices) {
                var effective=LocalDate.parse(text(notice,"effective"));
                var fetched=Instant.parse(text(notice,"fetchedAt"));
                vn.football.ingestion.EvidenceTime.check(fetched,age);
                if (HighlightlyImport.count(notice.path("index"))!=expected++ ||
                        !text(notice,"url").startsWith("https://") || effective.isAfter(through.atZone(ZoneOffset.UTC).toLocalDate())
                        || fetched.isBefore(effective.atStartOfDay(ZoneOffset.UTC).toInstant())
                        || previous!=null && effective.isBefore(previous)
                        || !notice.path("players").isArray() || notice.path("players").isEmpty())
                    throw new IllegalStateException("UNVERIFIED_NOTICE");
                previous=effective;
                for (var link:notice.path("players")) {
                    long external=id(link.path("id"));
                    String source=text(link,"sourceId");
                    text(link,"evidence");
                    if (!members.add(external) || links.computeIfAbsent(source,k->external)!=external
                            || !reverse.computeIfAbsent(external,k->source).equals(source))
                        throw new IllegalStateException("AMBIGUOUS_PLAYER");
                }
            }
            players.addAll(members);
            registrations.put(key,new Registration(key,club,text(team,"aliasEvidence"),members));
        }
        if (players.isEmpty()) throw new IllegalStateException("INCOMPLETE_ROSTER");
        return new Plan(through,registrations,players);
    }

    Duration ttl(HighlightlyImport.Season scope) {
        boolean current=input.db().queryForObject("select is_current from season where id=?",Boolean.class,scope.id());
        return Duration.ofDays(current?7:30);
    }

    JsonNode profile(long external) {
        var profile=input.one("players/"+external,external);
        text(profile,"fullName");
        var position=profile.at("/profile/position/main");
        if (!position.isMissingNode() && !position.isNull() && (!position.isString() || position.asString().isBlank()))
            throw new IllegalStateException("INVALID_POSITION");
        var normalized=input.json().createObjectNode().put("id",external).put("name",text(profile,"fullName"));
        if (position.isString()) normalized.put("position",position.asString());
        return normalized;
    }
}
