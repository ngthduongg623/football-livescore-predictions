package vn.football.catalog;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.football.ingestion.*;

@Service
public class PlayerImporter {
    private final JdbcTemplate db;
    private final FootballClient client;
    private final ImportPublisher publisher;
    private final JsonMapper json;

    public PlayerImporter(JdbcTemplate db, FootballClient client, ImportPublisher publisher, JsonMapper json) {
        this.db=db;
        this.client=client;
        this.publisher=publisher;
        this.json=json;
    }

    private record Season(long id, int league, int year) {}

    public void refresh(boolean current) {
        var seasons=db.query("""
            select s.id,l.external_id,s.start_year from league l
            join season c on c.league_id=l.id and c.is_current
            join season s on s.league_id=l.id and s.start_year=c.start_year-?
            where l.provider=?
            -- A partial quota stop keeps its place. Local data errors rotate to the back.
            order by (select max(r.id) from import_run r
                where r.provider=l.provider and r.scope='players:'||s.id
                  and r.error_code is distinct from 'QUOTA') nulls first,l.id
            """,(rs,n)->new Season(rs.getLong(1),rs.getInt(2),rs.getInt(3)),current?0:1,ImportPublisher.PROVIDER);
        FootballClient.syncIndependent(client,seasons,this::refresh);
    }

    private void refresh(Season s) {
        long run=publisher.begin("players:"+s.id);
        try {
            client.forEachPage("players",Map.of("league",s.league,"season",s.year),body->{
                var rows=validatedPage(body);
                publisher.stage(run,body.at("/paging/current").asInt(),body.at("/paging/total").asInt(),rows.toString());
            });
            publisher.publishChecked(run,null,(pages,duplicate)->{
                var active=publisher.activeTeamIds(s.id);
                if (!duplicate) db.update("delete from player_season_team where season_id=?",s.id);
                for (var page:pages) for (var row:json.readTree(page)) {
                    for (var line:row.path("statistics")) {
                        if (inSeason(s,line) && !active.contains(line.at("/team/id").asLong()))
                            throw new IllegalStateException("INACTIVE_TEAM");
                    }
                    if (!duplicate) save(s,row);
                }
            });
        } catch (RuntimeException failure) {
            publisher.fail(run,failure);
            throw failure;
        }
    }

    public static JsonNode validatedPage(JsonNode body) {
        var rows=body.path("response");
        if (!rows.isArray() || rows.isEmpty()) throw new IllegalStateException("EMPTY_PLAYERS");
        if (body.has("results") && (!body.get("results").isIntegralNumber()
                || body.get("results").asLong()!=rows.size())) throw new IllegalStateException("SHORT_PAGE");
        for (var row:rows) {
            var name=row.at("/player/name");
            if (!name.isString() || name.asString().isBlank()) throw new IllegalStateException("MISSING_PLAYER_NAME");
        }
        return rows;
    }

    private static Integer stat(JsonNode line,String path) {
        var value=line.at(path);
        if (value.isMissingNode() || value.isNull()) return null;
        if (!value.isIntegralNumber() || !value.canConvertToInt()) throw new IllegalStateException("INVALID_STAT");
        return value.asInt();
    }

    private static boolean inSeason(Season s,JsonNode line) {
        return line.at("/league/id").asInt()==s.league && line.at("/league/season").asInt()==s.year;
    }

    private void save(Season s,JsonNode row) {
        var player=row.path("player");
        long id=db.queryForObject("""
            insert into player(provider,external_id,name) values(?,?,?)
            on conflict(provider,external_id) do update set name=excluded.name returning id
            """,Long.class,ImportPublisher.PROVIDER,player.path("id").asLong(),player.path("name").asString());
        boolean found=false;
        for (var line:row.path("statistics")) {
            if (!inSeason(s,line)) continue;
            var position=line.at("/games/position");
            int count=db.update("""
                insert into player_season_team(player_id,season_id,team_id,position,appearances,goals,assists)
                select ?,?,id,?,?,?,? from team where provider=? and external_id=?
                """,id,s.id,position.isString()?position.asString():null,stat(line,"/games/appearences"),
                stat(line,"/goals/total"),stat(line,"/goals/assists"),ImportPublisher.PROVIDER,line.at("/team/id").asLong());
            if (count!=1) throw new IllegalStateException("INVALID_TEAM");
            found=true;
        }
        if (!found) throw new IllegalStateException("MISSING_STATISTICS");
    }
}
