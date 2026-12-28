package vn.football.standings;

import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import vn.football.ingestion.FootballClient;
import vn.football.ingestion.ImportPublisher;

@Service
public class StandingsImporter {
    private final JdbcTemplate db;
    private final FootballClient client;
    private final ImportPublisher publisher;

    public StandingsImporter(JdbcTemplate db, FootballClient client, ImportPublisher publisher) {
        this.db = db;
        this.client = client;
        this.publisher = publisher;
    }

    private record Stage(long id, long season, int league, int year) {}

    public void refresh(boolean current) {
        // The five supported leagues each publish one regular-season table.
        var stages = db.query("""
            select g.id,s.id,l.external_id,s.start_year from league l
            join season c on c.league_id=l.id and c.is_current
            join season s on s.league_id=l.id and s.start_year=c.start_year-?
            join stage g on g.season_id=s.id and g.has_table and g.group_code='ALL'
            left join publication p on p.provider=l.provider and p.scope='standings:'||g.id
            where l.provider=? order by p.confirmed_at nulls first,l.id
            """, (rs,n)->new Stage(rs.getLong(1),rs.getLong(2),rs.getInt(3),rs.getInt(4)),
            current ? 0 : 1, ImportPublisher.PROVIDER);
        FootballClient.syncIndependent(client,stages,this::refresh);
    }

    private void refresh(Stage stage) {
        long run = publisher.begin("standings:"+stage.id());
        try {
            var body = client.get("standings",Map.of("league",stage.league(),"season",stage.year()));
            var rows=validatedRows(body,stage.league(),stage.year());
            Instant timestamp=rows.valueStream().map(row -> OffsetDateTime.parse(row.path("update").asString()).toInstant())
                .max(Instant::compareTo).orElseThrow();
            publisher.stage(run,1,1,rows.toString());
            publisher.publishChecked(run,timestamp,(ignored,duplicate) -> save(stage,run,timestamp,rows,duplicate));
        } catch (RuntimeException failure) {
            publisher.fail(run);
            throw failure;
        }
    }

    public static JsonNode validatedRows(JsonNode body,int leagueId,int year) {
        var league=body.at("/response/0/league");
        var groups=league.path("standings");
        var rows=groups.path(0);
        if (body.path("response").size()!=1 || body.at("/paging/total").asInt(1)!=1
                || body.at("/paging/current").asInt(1)!=1 || league.path("id").asInt()!=leagueId
                || league.path("season").asInt()!=year || groups.size()!=1
                || !rows.isArray() || rows.isEmpty()) throw new IllegalStateException("INVALID_STANDINGS");
        var teams=new HashSet<Long>();
        var ranks=new HashSet<Integer>();
        for (var row:rows) {
            int rank=number(row,"/rank");
            long team=row.at("/team/id").asLong();
            int played=number(row,"/all/played"), won=number(row,"/all/win");
            int drawn=number(row,"/all/draw"), lost=number(row,"/all/lose");
            int gf=number(row,"/all/goals/for"), ga=number(row,"/all/goals/against");
            number(row,"/points");
            if (team<=0 || !teams.add(team) || rank<=0 || !ranks.add(rank)
                    || won<0 || drawn<0 || lost<0 || gf<0 || ga<0
                    || played!=(long)won+drawn+lost || number(row,"/goalsDiff")!=gf-ga
                    || !row.path("update").isString()) throw new IllegalStateException("INVALID_TABLE_ROW");
            OffsetDateTime.parse(row.path("update").asString());
        }
        return rows;
    }

    private static int number(JsonNode row, String field) {
        var value=row.at(field);
        if (!value.isIntegralNumber() || !value.canConvertToInt()) throw new IllegalStateException("INVALID_TABLE_ROW");
        return value.asInt();
    }

    private void save(Stage stage,long run,Instant published,JsonNode rows,boolean duplicate) {
        Map<Long,Long> teams=new HashMap<>();
        db.query("""
            select t.external_id,t.id from participation p join team t on p.team_id=t.id
            where p.season_id=? and p.active and t.provider=?
              and (not exists(select from fixture f join stage g on g.id=f.stage_id
                     where f.season_id=p.season_id and g.name='Relegation Round'
                       and t.id in (f.home_id,f.away_id))
                   or exists(select from fixture f where f.stage_id=? and t.id in (f.home_id,f.away_id)))
            for share of p
            """,rs->{ teams.put(rs.getLong(1),rs.getLong(2)); },stage.season(),ImportPublisher.PROVIDER,stage.id());
        if (teams.size()!=rows.size()) throw new IllegalStateException("INCOMPLETE_STANDINGS");
        var participants=new HashSet<>(teams.keySet());
        for (var row:rows) {
            if (!participants.remove(row.at("/team/id").asLong())) throw new IllegalStateException("INVALID_TEAM");
        }
        if (duplicate) return;
        long snapshot=db.queryForObject("""
            insert into table_snapshot(stage_id,published_at,import_id) values (?,?,?) returning id
            """,Long.class,stage.id(),Timestamp.from(published),run);
        for (var row : rows) {
            long team=teams.get(row.at("/team/id").asLong());
            db.update("""
                insert into table_row(snapshot_id,team_id,rank,played,won,drawn,lost,goals_for,goals_against,goal_difference,points)
                values (?,?,?,?,?,?,?,?,?,?,?)
                """,snapshot,team,number(row,"/rank"),number(row,"/all/played"),number(row,"/all/win"),
                number(row,"/all/draw"),number(row,"/all/lose"),number(row,"/all/goals/for"),
                number(row,"/all/goals/against"),number(row,"/goalsDiff"),number(row,"/points"));
        }
    }
}
