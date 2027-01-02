package vn.football.catalog;

import java.time.Instant;
import java.util.*;
import tools.jackson.databind.JsonNode;
import vn.football.ingestion.HighlightlyImport;
import static vn.football.ingestion.HighlightlyImport.id;
import static vn.football.catalog.HighlightlyRoster.*;

/** A match sheet proves membership for this fixture only, including unused substitutes. */
record MatchRoster(HighlightlyImport input) {
    record Game(long match,long home,long away,String league,String homeName,String awayName) {}
    record Entry(long team,String name,String position,boolean starter) {}
    record Sample(Game game,Plan plan,Map<Long,Entry> entries,tools.jackson.databind.node.ObjectNode proof) {}

    Game latest(long season) {
        return input.db().query("""
            select x.external_id,h.external_id,a.external_id,l.name,ht.name,at.name
            from fixture f join publication p on p.import_id=f.schedule_import and p.provider='highlightly'
            join fixture_source x on x.internal_id=f.id and x.provider=p.provider
            join team_source h on h.internal_id=f.home_id and h.provider=p.provider
            join team_source a on a.internal_id=f.away_id and a.provider=p.provider
            join team ht on ht.id=f.home_id join team at on at.id=f.away_id
            join season s on s.id=f.season_id join league l on l.id=s.league_id
            where f.season_id=? and f.status='FINISHED' and f.kickoff_at is not null
            order by f.kickoff_at desc,f.id limit 1
            """,(rs,n)->new Game(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getString(4),
                rs.getString(5),rs.getString(6)),season).stream().findFirst()
            .orElseThrow(()->new IllegalStateException("NO_RESULT"));
    }

    void check(long season) {
        if (input.db().queryForObject("""
            select exists(select from publication p join import_run r on p.import_id=r.id
            where p.provider='highlightly' and p.scope=? and not r.squad_partial)
            """,Boolean.class,"players:"+season)) throw new IllegalStateException("FULL_ROSTER_AVAILABLE");
    }

    Sample fetch(HighlightlyImport.Season season) {
        check(season.id());
        var game=latest(season.id());
        Instant started=Instant.now();
        var data=input.get("lineups/"+game.match());
        if (data.isArray() && data.size()==1) data=data.get(0);
        if (!data.isObject() || (data.has("matchId") && id(data.path("matchId"))!=game.match()))
            throw new IllegalStateException("WRONG_LINEUP");
        var entries=new LinkedHashMap<Long,Entry>();
        var teams=new LinkedHashMap<Long,Registration>();
        var proof=input.json().createObjectNode().put("mode","MATCH").put("matchId",game.match())
            .put("leagueId",season.league()).put("year",season.year());
        var sides=proof.putArray("teams");
        for (boolean home:List.of(true,false)) {
            long team=home?game.home():game.away();
            var side=data.path(home?"homeTeam":"awayTeam");
            if (id(side.path("id"))!=team) throw new IllegalStateException("WRONG_LINEUP_TEAM");
            var members=new TreeSet<Long>();
            for (var line:side.path("initialLineup"))
                for (var player:line) add(team,player,true,members,entries);
            for (var player:side.path("substitutes")) add(team,player,false,members,entries);
            if (members.isEmpty()) throw new IllegalStateException("EMPTY_LINEUP");
            var evidence=sides.addObject().put("teamId",team);
            evidence.set("playerIds",input.json().valueToTree(members));
            var starters=evidence.putArray("starterIds");
            for (long member:members) if (entries.get(member).starter()) starters.add(member);
            var alias=new Club(game.league(),home?game.homeName():game.awayName());
            teams.put(team,new Registration(team,alias,"lineups/"+game.match(),members));
        }
        var at=input.api().originalTime(started);
        return new Sample(game,new Plan(at,teams,new TreeSet<>(entries.keySet())),entries,proof);
    }

    private static void add(long team,JsonNode player,boolean starter,Set<Long> members,Map<Long,Entry> entries) {
        if (!player.hasNonNull("id") || !player.path("name").isString() || player.path("name").asString().isBlank()) return;
        long key=id(player.path("id"));
        var position=player.path("position");
        String role=position.isString() && !position.asString().isBlank()?position.asString().strip():null;
        if (!members.add(key) || entries.putIfAbsent(key,new Entry(team,text(player,"name"),role,starter))!=null)
            throw new IllegalStateException("DUPLICATE_PLAYER");
    }
}
