package vn.football.ingestion;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** All IDs, notices and measurements are synthetic. Never connects to a provider. */
final class CoverageFeed extends HighlightlyClient {
    private final JsonMapper json=new JsonMapper();
    private final Map<String,List<JsonNode>> pages=new HashMap<>();
    private final Map<String,JsonNode> singles=new HashMap<>();
    int requests;
    boolean interrupt=true,omitStats;
    final Instant now=Instant.now().minusSeconds(2);

    CoverageFeed(Path root,JsonNode config) throws Exception {
        super(null,"offline",null,new JsonMapper(),ms->{});
        Files.createDirectories(root.resolve("registrations"));
        var links=json.createArrayNode();
        for(int i=1;i<=3;i++) links.addObject().put("kind","TEAM").put("internal",i)
            .put("external",i==3?999:3397300+i).put("evidence","test");
        json.writeValue(root.resolve("identities.json").toFile(),links);
        for(var league:config) {
            int id=league.path("leagueId").asInt();
            String name=league.path("name").asString();
            var source=json.createObjectNode().put("id",id).put("name",name);
            source.putObject("country").put("name",league.path("country").asString());
            var years=source.putArray("seasons");
            pages.put(league.path("country").asString(),List.of(source));
            for(var period:league.path("years")) {
                int year=period.path("year").asInt();
                years.addObject().put("season",year);
                ((ObjectNode)period).put("status","OBSERVED").put("startsOn",year+"-08-01")
                    .put("endsOn",(year+1)+"-05-31").put("sourceUrl","https://example.org/calendar")
                    .put("verifiedAt",now.toString()).putArray("confirmedRanges");
                String key=id+"-"+year;
                var games=new ArrayList<JsonNode>();
                pages.put(key,games);
                var ref=json.createObjectNode().put("id",id).put("name",name).put("season",year);
                var table=json.createObjectNode();
                table.set("league",ref);
                var ranks=table.putArray("groups").addObject().put("name",name).putArray("standings");
                if (year==2026 && (id==33973 || id==119924))
                    ((ObjectNode)table.at("/groups/0")).put("name",(id==33973?name:"LaLiga")+" 26/27");
                singles.put(key,table);
                var proof=json.createObjectNode().put("leagueId",id).put("year",year).put("through",now.toString());
                var registrations=proof.putArray("teams");
                int size=Set.of(52695,67162).contains(id)?18:20;
                for(int n=1;n<=size+(id==67162?1:0);n++) {
                    int team=id*100+n;
                    String club=n==1?"Mapped":"Club "+team;
                    var side=json.createObjectNode().put("id",team).put("name",club);
                    if(n<=size) {
                        var rank=ranks.addObject().put("position",n).put("points",0);
                        rank.set("team",side);
                        rank.putObject("total").put("games",0).put("wins",0).put("draws",0)
                            .put("loses",0).put("scoredGoals",0).put("receivedGoals",0);
                    }
                    var entry=registrations.addObject().put("teamId",team).put("club",club)
                        .put("league",name).put("aliasEvidence","test").put("noticeCount",1);
                    entry.putArray("notices").addObject().put("index",0).put("url","https://example.org/list")
                        .put("effective",year+"-08-01").put("fetchedAt",now.toString()).putArray("players")
                        .addObject().put("sourceId","reg"+team).put("id",team).put("evidence","test");
                    singles.put("players/"+team,json.createArrayNode().add(json.createObjectNode().put("id",team).put("fullName","Test "+team)));
                    var stats=json.createObjectNode().put("id",team);
                    var lines=stats.putArray("perCompetition");
                    for(String label:List.of("25/26","26/27"))
                        lines.addObject().put("season",label).put("type","national league").put("league",name)
                            .put("club",club).put("gamesPlayed",1).put("goals",0);
                    singles.put("players/"+team+"/statistics",json.createArrayNode().add(stats));
                    if(n%2!=0 && n<=size) continue;
                    long match=year*100000000L+team;
                    var game=json.createObjectNode().put("id",match).put("round",n>size?"Final":"Regular Season - 1")
                        .put("date",year+"-12-06T10:00:00Z");
                    game.set("league",ref);
                    var home=ranks.get(n-2).path("team");
                    game.set("homeTeam",home);
                    game.set("awayTeam",side);
                    game.putObject("state").put("description","Finished").putObject("score").put("current","0 - 0");
                    game.putArray("events").addObject().put("type","Yellow card").put("time","12").set("team",home);
                    var sides=game.putArray("statistics");
                    for(var teamRef:List.of(home,side)) {
                        var values=sides.addObject();
                        values.set("team",teamRef);
                        var fields=values.putArray("statistics");
                        for(String field:List.of("Total shots","Shots on target"))
                            fields.addObject().put("displayName",field).put("value",1);
                    }
                    if (key.equals("52695-2025")) {
                        var sheet=json.createObjectNode().put("matchId",match);
                        for (String field:List.of("homeTeam","awayTeam")) {
                            long external=game.path(field).path("id").asLong();
                            var group=sheet.putObject(field).put("id",external);
                            group.putArray("initialLineup").addArray().addObject().put("id",external).put("name","Test "+external);
                            group.putArray("substitutes").addObject().put("id",external+90000000).put("name","Sub");
                        }
                        singles.put("lineups/"+match,sheet);
                        for (var stat:sides) ((tools.jackson.databind.node.ArrayNode)stat.path("statistics")).remove(0);
                        singles.put("statistics/"+match,json.createArrayNode());
                    }
                    games.add(game);
                    singles.put("matches/"+match,json.createArrayNode().add(game));
                }
                if (!key.equals("52695-2025")) json.writeValue(root.resolve("registrations/"+key+".json").toFile(),proof);
            }
        }
    }

    @Override JsonNode get(String path,Map<String,?> params) {
        requests++;
        if(omitStats && path.startsWith("statistics/")) return json.createArrayNode();
        if(omitStats && path.startsWith("matches/")) {
            var result=singles.get(path).deepCopy();
            ((ObjectNode)result.get(0)).putArray("statistics");
            return result;
        }
        String pair=params.get("leagueId")+"-"+params.get("season");
        if(!params.containsKey("offset")) return Objects.requireNonNull(singles.get(path.equals("standings")?pair:path),path);
        int offset=(int)params.get("offset");
        if(interrupt && offset==1) throw new IllegalStateException("QUOTA");
        var rows=pages.get(path.equals("leagues")?params.get("countryName"):pair);
        return json.valueToTree(Map.of("pagination",Map.of("offset",offset,"limit",100,"totalCount",rows.size()),
            "data",List.of(rows.get(offset))));
    }
}
