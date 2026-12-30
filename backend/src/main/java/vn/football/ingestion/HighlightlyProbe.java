package vn.football.ingestion;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Capability sampling only. No publisher or production activation dependency. */
@Component
@Profile("probe & !free & !demo & !real & !coverage")
final class HighlightlyProbe implements ApplicationRunner {
    private final HighlightlyClient client;
    private final JsonMapper json;
    private final Path directory;

    HighlightlyProbe(HighlightlyClient client,JsonMapper json,@Value("${football.report-dir:target}") String dir) {
        this.client=client;
        this.json=json;
        this.directory=Path.of(dir);
    }

    record Shot(long teamId,Integer total,Integer onTarget,String totalField) {}
    private static Integer value(JsonNode stat) {
        var n=stat.path("value");
        return n.isIntegralNumber() && n.asInt(-1)>=0 ? n.asInt() : null;
    }

    static List<Shot> shots(JsonNode stats,JsonNode match) {
        List<Shot> result=new ArrayList<>();
        for(String side:List.of("homeTeam","awayTeam")) {
            long id=match.path(side).path("id").asLong(-1);
            Integer total=null,onTarget=null;
            String field=null;
            boolean seen=false;
            for(var row:stats) {
                if(row.at("/team/id").asLong(-1)!=id) continue;
                if(seen || id<=0) throw HighlightlyClient.invalid();
                seen=true;
                for(var stat:row.path("statistics")) {
                    String name=stat.path("displayName").asString("");
                    if(name.equalsIgnoreCase("Total shots")) {
                        if(field!=null) throw HighlightlyClient.invalid();
                        total=value(stat);
                        field=name;
                    }
                    if(name.equalsIgnoreCase("Shots on target")) {
                        if(onTarget!=null) throw HighlightlyClient.invalid();
                        onTarget=value(stat);
                    }
                }
            }
            if(total!=null && onTarget!=null && onTarget>total) throw HighlightlyClient.invalid();
            result.add(new Shot(id,total,onTarget,field));
        }
        return result;
    }

    private static final class Sample {
        public final int leagueId,season;
        public final String bounds;
        public final String roster="NOT_CHECKED";
        public final String rosterReason="REGISTRATION_EVIDENCE_REQUIRED";
        public String shots="NOT_CHECKED",player="NOT_CHECKED",reason="PENDING";
        public final List<Map<String,Object>> attempts=new ArrayList<>();
        public long playerId;
        public final Map<Long,Set<Long>> lineupCandidates=new TreeMap<>();
        public boolean profileVerified;
        public final List<Map<String,Object>> candidates=new ArrayList<>();
        private final List<JsonNode> fixtures=new ArrayList<>();
        Sample(int leagueId,int season,String bounds) {
            this.leagueId=leagueId;
            this.season=season;
            this.bounds=bounds;
        }
    }

    private void samplePage(Sample s,boolean current,boolean discovery) {
        // This is a single sample page, never a claim of complete pagination.
        int offset=current?200:0;
        var page=client.get("matches",Map.of("leagueId",s.leagueId,"season",s.season,"limit",100,"offset",offset));
        if(!page.path("data").isArray() || page.at("/pagination/offset").asInt(-1)!=offset) throw HighlightlyClient.invalid();
        int skip=discovery?2:0;
        for(var fixture:page.path("data")) {
            if(fixture.at("/league/id").asInt()!=s.leagueId || fixture.at("/league/season").asInt()!=s.season)
                throw HighlightlyClient.invalid();
            if("Finished".equals(fixture.at("/state/description").asString(""))) {
                if(skip>0) { skip--; continue; }
                s.fixtures.add(fixture);
            }
            if(s.fixtures.size()==2) break;
        }
        if(s.fixtures.isEmpty()) {
            s.reason="NO_FINISHED_SAMPLE";
            return;
        }
        detail(s,0);
        if(discovery) discover(s);
    }

    private void discover(Sample s) {
        var fixture=s.fixtures.getFirst();
        var result=client.get("lineups/"+fixture.path("id").asLong(),Map.of());
        if(result.isArray() && result.size()==1) result=result.get(0);
        for(String side:List.of("homeTeam","awayTeam")) {
            long team=HighlightlyImport.id(fixture.path(side).path("id"));
            if(HighlightlyImport.id(result.path(side).path("id"))!=team) throw HighlightlyClient.invalid();
            s.lineupCandidates.put(team,vn.football.catalog.HighlightlyRoster.lineupIds(result.path(side)));
        }
        if(s.playerId>0) {
            var player=client.get("players/"+s.playerId,Map.of());
            s.profileVerified=player.isArray() && player.size()==1 && player.at("/0/id").asLong()==s.playerId
                && !player.at("/0/fullName").asString("").isBlank();
        }
    }

    private void detail(Sample s,int index) {
        var fixture=s.fixtures.get(index);
        long id=fixture.path("id").asLong(-1);
        if(id<=0) throw HighlightlyClient.invalid();
        var body=client.get("matches/"+id,Map.of());
        if(!body.isArray() || body.size()!=1) throw HighlightlyClient.invalid();
        var match=body.get(0);
        for(String path:List.of("/id","/league/id","/league/season","/homeTeam/id","/awayTeam/id",
                "/state/description","/state/score/current"))
            if(match.at(path).isMissingNode() || !match.at(path).equals(fixture.at(path))) throw HighlightlyClient.invalid();
        long home=match.at("/homeTeam/id").asLong(),away=match.at("/awayTeam/id").asLong();
        if(home<=0 || away<=0 || home==away) throw HighlightlyClient.invalid();
        int events=0;
        for(var event:match.path("events")) {
            long team=event.at("/team/id").asLong();
            if(team!=home && team!=away) continue;
            events++;
            if(s.playerId==0 && event.path("playerId").asLong()>0) s.playerId=event.path("playerId").asLong();
        }
        var attempt=new LinkedHashMap<String,Object>();
        s.attempts.add(attempt);
        attempt.put("matchId",id);
        attempt.put("checkedAt",Instant.now().toString());
        attempt.put("events",events);
        var stats=shots(match.path("statistics"),match);
        attempt.put("statistics",stats);
        attempt.put("endpoint","matches/"+id);
        s.shots="MISSING";
        s.reason="DIRECT_SHOTS_OR_EVENTS_MISSING";
        if(index==0 && stats.stream().anyMatch(x->x.total()==null)) {
            var other=client.get("statistics/"+id,Map.of());
            if(!other.isArray()) throw HighlightlyClient.invalid();
            var extra=shots(other,match);
            attempt.put("alternateStatistics",extra);
            if(extra.stream().allMatch(x->x.total()!=null && x.onTarget()!=null)) {
                stats=extra;
                attempt.put("endpoint","statistics/"+id);
            }
        }
        if(events>0 && stats.stream().allMatch(x->x.total()!=null && x.onTarget()!=null)) {
            s.shots="OBSERVED";
            s.reason="DIRECT_FIELDS";
        }
    }

    private void profile(Sample s) {
        if(s.playerId==0) return;
        var result=client.get("players/"+s.playerId+"/statistics",Map.of());
        if(!result.isArray() || result.size()!=1 || result.at("/0/id").asLong()!=s.playerId) throw HighlightlyClient.invalid();
        String season=String.format(Locale.ROOT,"%02d/%02d",s.season%100,(s.season+1)%100);
        for(var item:result.at("/0/perCompetition")) {
            if(!"national league".equals(item.path("type").asString("")) ||
               !season.equals(item.path("season").asString(""))) continue;
            var candidate=new LinkedHashMap<String,Object>();
            for(String key:List.of("league","club","season","gamesPlayed","goals","assists"))
                candidate.put(key,item.path(key));
            s.candidates.add(candidate);
        }
        // Labels alone do not prove club identity.
        s.player=s.candidates.isEmpty()?"MISSING":"NOT_CHECKED";
    }

    private String attempt(Sample s,Runnable action) {
        try { action.run(); return null; }
        catch(IllegalStateException failure) {
            String code=String.valueOf(failure.getMessage());
            s.reason=Set.of("MISSING_KEY","AUTH","QUOTA","BAD_REQUEST","PLAN_RESTRICTION","TIMEOUT",
                    "UPSTREAM","INTERRUPTED","INVALID_DATA").contains(code)?code:"INVALID_DATA";
            return Set.of("MISSING_KEY","AUTH","QUOTA","INTERRUPTED").contains(s.reason)?s.reason:null;
        }
    }

    @Override public void run(ApplicationArguments args) throws Exception {
        boolean discovery=args!=null && args.containsOption("discovery");
        var rows=new ArrayList<Sample>();
        String stop=null;
        try(var input=new ClassPathResource("highlightly/seasons.json").getInputStream()) {
            for(var league:json.readTree(input)) {
                for(var year:league.path("years")) {
                    var s=new Sample(league.path("leagueId").asInt(),year.path("year").asInt(),year.path("status").asString());
                    rows.add(s);
                    if(stop==null) stop=attempt(s,()->samplePage(s,s.season==league.path("current").asInt(),discovery));
                    else s.reason=stop;
                }
            }
        }
        // Give every pair a first sample before revisiting any league.
        for(var s:rows) if(stop==null) stop=attempt(s,()->profile(s));
        for(var s:rows) if(!discovery && stop==null && s.fixtures.size()>1 && "MISSING".equals(s.shots))
            stop=attempt(s,()->detail(s,1));
        Files.createDirectories(directory);
        Path tmp=Files.createTempFile(directory,"probe-", ".tmp");
        try {
            json.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(),Map.of(
                "provider","highlightly","checkedAt",Instant.now().toString(),"rows",rows,
                "stopReason",stop==null?"SAMPLE_COMPLETE":stop));
            Files.move(tmp,directory.resolve("probe-report.json"),StandardCopyOption.ATOMIC_MOVE,
                       StandardCopyOption.REPLACE_EXISTING);
        } finally {Files.deleteIfExists(tmp);}
    }
}
