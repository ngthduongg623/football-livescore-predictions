package vn.football.standings;

import java.time.Instant;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;
import vn.football.api.ApiExceptionHandler.Failure;
import vn.football.api.ApiResponse;
import vn.football.ingestion.ScheduleSource;

@Repository
public class StandingsRepository {
    record Team(String id,String name,boolean active) {}
    record Row(int rank,Team team,int played,int won,int drawn,int lost,Integer goalsFor,Integer goalsAgainst,
               Integer goalDifference,int points) {}
    record Table(String seasonId,String stageId,boolean hasTable,Instant publishedAt,Instant confirmedAt,List<Row> rows) {}
    private record Stage(long id,boolean hasTable) {}
    private record Publication(Instant confirmed,boolean stale) {}
    private record Snapshot(long id,Instant published) {}

    private final JdbcTemplate db;
    private final Environment environment;
    private final String mode;

    public StandingsRepository(JdbcTemplate db,Environment env) {
        this.db=db;
        boolean demo=env.matchesProfiles("demo");
        environment=env;
        mode=demo ? "DEMO" : env.matchesProfiles("free")?"FREE":"REAL";
    }

    private Publication publication(ScheduleSource source,String scope) {
        return db.query("""
            select p.confirmed_at,exists(select 1 from import_run r where r.provider=p.provider
                and r.scope=p.scope and r.status='FAILED' and r.id>p.import_id)
            from publication p where p.provider=? and p.scope=? and %s
            """.formatted(source.published()),(rs,n)->new Publication(rs.getTimestamp(1).toInstant(),rs.getBoolean(2)),source.provider(),scope)
            .stream().findFirst().orElseThrow(()->new Failure(503));
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public ApiResponse<Table> read(long league,long season,Long stageId) {
        var source=ScheduleSource.resolve(db,environment);
        var provider=source.provider();
        var catalog=publication(source,"catalog");
        if (!db.queryForObject(source.highlightly() ?
                "select exists(select from season c where c.league_id=? and c.is_current and "+source.league()+")" :
                "select exists(select from league where id=? and provider=?)",
                Boolean.class,league,provider)) throw new Failure(404);
        var stages=db.query("""
            select g.id,g.has_table from stage g join season s on s.id=g.season_id
            join season c on c.league_id=s.league_id and c.is_current
            where s.league_id=? and s.id=? and s.start_year in (c.start_year,c.start_year-1)
            """,(rs,n)->new Stage(rs.getLong(1),rs.getBoolean(2)),league,season);
        if (stageId==null && stages.size()!=1) throw new Failure(400);
        var stage=stages.stream().filter(g->stageId==null || g.id()==stageId)
            .findFirst().orElseThrow(()->new Failure(400));
        String seasonKey=Long.toString(season), stageKey=Long.toString(stage.id());
        if (!stage.hasTable()) {
            return new ApiResponse<>(new Table(seasonKey,stageKey,false,null,catalog.confirmed(),List.of()),
                new ApiResponse.Meta(mode,catalog.confirmed(),catalog.stale()));
        }
        var table=publication(source,"standings:"+stage.id());
        // An identical re-import advances the confirmation without duplicating the snapshot.
        var snapshot=db.query("""
            select b.id,b.published_at from table_snapshot b join import_run r on r.id=b.import_id
            where b.stage_id=? and r.status='SUCCEEDED' and r.provider=? and r.scope=?
            and (r.provider<>'highlightly' or exists(select from provider_batch a where a.batch_id=r.batch_id
                and a.provider=r.provider and a.status='ACTIVE'))
            order by b.published_at desc,b.id desc limit 1
            """,(rs,n)->new Snapshot(rs.getLong(1),rs.getTimestamp(2).toInstant()),
            stage.id(),provider,"standings:"+stage.id()).stream().findFirst().orElseThrow(()->new Failure(503));
        var rows=db.query("""
            select b.rank,t.id,t.name,b.played,b.won,b.drawn,b.lost,b.goals_for,b.goals_against,b.goal_difference,b.points,
                   p.active
            from table_row b join team t on t.id=b.team_id
            join participation p on p.team_id=t.id and p.season_id=?
            where b.snapshot_id=? order by b.rank
            """,(rs,n)->new Row(rs.getInt(1),new Team(rs.getString(2),rs.getString(3),rs.getBoolean("active")),rs.getInt(4),
            rs.getInt(5),rs.getInt(6),rs.getInt(7),rs.getObject(8,Integer.class),rs.getObject(9,Integer.class),rs.getObject(10,Integer.class),rs.getInt(11)),season,snapshot.id());
        if (rows.isEmpty()) throw new Failure(503);
        Instant confirmed=catalog.confirmed().isBefore(table.confirmed()) ? catalog.confirmed() : table.confirmed();
        return new ApiResponse<>(new Table(seasonKey,stageKey,true,snapshot.published(),table.confirmed(),rows),
            new ApiResponse.Meta(mode,confirmed,catalog.stale() || table.stale()
                || rows.stream().anyMatch(row -> !row.team().active())));
    }
}
