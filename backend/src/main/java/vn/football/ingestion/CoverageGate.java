package vn.football.ingestion;

import java.time.*;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** The same fail-closed predicate is used when issuing a report and under the activation lock. */
final class CoverageGate {
    static final List<String> KEYS=List.of("schedule","standings","details","player","roster");
    final JsonMapper json;
    final JsonNode config;
    private final Map<String,String> expected=new HashMap<>();

    CoverageGate(JsonMapper json) {
        this.json=json;
        try(var in=new ClassPathResource("highlightly/seasons.json").getInputStream()) {
            config=json.readTree(in);
        } catch(java.io.IOException e) { throw new IllegalStateException("MISSING_CATALOG",e); }
        for(var league:config) {
            require(league.path("current").asInt()==league.path("previous").asInt()+1);
            for(var period:List.of("current","previous"))
                expected.put(league.path("leagueId").asInt()+"/"+league.path(period).asInt()+"/"+period,
                    league.path("name").asString());
        }
        require(expected.size()==10);
    }

    ObjectNode empty(UUID run,Instant now,int remaining,String reason) {
        var report=json.createObjectNode().put("provider","highlightly").put("runId",run.toString())
            .put("checkedAt",now.toString()).put("remaining",remaining).put("passed",false);
        var rows=report.putArray("rows");
        for(var league:config) for(var period:List.of("current","previous")) {
            var checks=rows.addObject().put("leagueId",league.path("leagueId").asInt())
                .put("league",league.path("name").asString()).put("season",league.path(period).asInt())
                .put("period",period).put("checkedAt",now.toString()).put("error",reason).putObject("checks");
            for(var name:KEYS) checks.putObject(name).put("status","NOT_CHECKED");
        }
        return report;
    }

    static Duration ttl(JsonNode row,String name) {
        boolean current="current".equals(row.path("period").asString());
        return Duration.ofDays(Set.of("schedule","standings").contains(name)?(current?1:7):(current?7:30));
    }

    void pass(ObjectNode row,String key,Instant fetched,Instant expires,Object evidence) {
        ((ObjectNode)row.path("checks")).putObject(key).put("status","PASS")
            .put("fetchedAt",fetched.toString()).put("expiresAt",expires.toString())
            .set("evidence",json.valueToTree(evidence));
    }

    static void require(boolean ok) {
        if (!ok) throw new IllegalStateException("INVALID_COVERAGE");
    }

    private static long number(JsonNode proof,String key) {
        var value=proof.path(key);
        require(value.isIntegralNumber() && value.canConvertToLong() && value.asLong()>=0);
        return value.asLong();
    }

    static void validateEvidence(JsonNode row,String name,JsonNode proof) {
        int teams=Set.of(67162,52695).contains(row.path("leagueId").asInt())?18:20;
        switch(name) {
            case "schedule" -> {
                require(number(proof,"id")>0 && number(proof,"match_id")>0 && proof.hasNonNull("kickoff_at"));
                long home=number(proof,"home_id"),away=number(proof,"away_id");
                require(home>0 && away>0 && home!=away);
                number(proof,"home_goals");
                number(proof,"away_goals");
            }
            case "details" -> {
                require(number(proof,"id")>0 && number(proof,"matchId")>0);
                for(String side:List.of("home","away")) {
                    long target=number(proof,side+"_target");
                    require(proof.path(side+"_shots").isNull() || target<=number(proof,side+"_shots"));
                }
            }
            case "standings" -> require(number(proof,"id")>0 && number(proof,"teams")==teams);
            case "player" -> {
                require(number(proof,"player_id")>0 && number(proof,"team_id")>0);
                number(proof,"appearances");
                number(proof,"goals");
            }
            case "roster" -> {
                var expected=teamIds(proof.path("requiredTeamIds"));
                if (proof.has("mode")) {
                    var game=row.at("/checks/schedule/evidence");
                    require("MATCH".equals(proof.path("mode").asString(""))
                        && number(proof,"matchId")==number(game,"match_id")
                        && expected.equals(Set.of(number(game,"home_id"),number(game,"away_id")))
                        && expected.contains(number(row.at("/checks/player/evidence"),"team_id")));
                } else require(expected.size()>=teams);
                require(number(proof,"teams")==expected.size()
                    && expected.equals(teamIds(proof.path("registeredTeamIds")))
                    && number(proof,"registrations")>=expected.size());
            }
            default -> throw new IllegalStateException("INVALID_COVERAGE");
        }
    }

    static Set<Long> teamIds(JsonNode values) {
        require(values.isArray());
        var result=new HashSet<Long>();
        for(var id:values) require(result.add(HighlightlyImport.id(id)));
        return result;
    }

    void validate(JsonNode report,UUID id,Instant now) {
        require("highlightly".equals(report.path("provider").asString("")) && report.path("passed").isBoolean()
            && report.path("passed").asBoolean() && id.toString().equals(report.path("runId").asString(""))
            && report.path("rows").isArray() && report.path("rows").size()==10);
        Instant checked=Instant.parse(report.path("checkedAt").asString());
        require(!checked.isAfter(now) && checked.plusSeconds(900).isAfter(now));
        var pending=new HashMap<>(expected);
        for(var row:report.path("rows")) {
            String pair=HighlightlyImport.id(row.path("leagueId"))+"/"+HighlightlyImport.id(row.path("season"))+"/"+row.path("period").asString();
            require(row.path("league").asString("").equals(pending.remove(pair)) && !row.hasNonNull("error")
                && row.path("checks").size()==KEYS.size());
            var at=Instant.parse(row.path("checkedAt").asString());
            require(!at.isAfter(checked));
            for(String name:KEYS) {
                var item=row.path("checks").path(name);
                require("PASS".equals(item.path("status").asString("")) && item.path("evidence").isObject()
                    && !item.path("evidence").isEmpty());
                validateEvidence(row,name,item.path("evidence"));
                Instant fetched=Instant.parse(item.path("fetchedAt").asString());
                Instant expires=Instant.parse(item.path("expiresAt").asString());
                if (fetched.isAfter(at)) throw new IllegalStateException("FUTURE_EVIDENCE");
                if (!expires.isAfter(now)) throw new IllegalStateException("EXPIRED_EVIDENCE");
                require(!expires.isAfter(fetched.plus(ttl(row,name))));
            }
        }
        require(pending.isEmpty());
    }
}
