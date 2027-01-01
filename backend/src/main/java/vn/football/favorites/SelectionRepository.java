package vn.football.favorites;

import java.util.*;
import vn.football.ingestion.ScheduleSource;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.football.api.ApiResponse.Meta;
import vn.football.matches.ScheduleRepository.Ref;

@Repository
public class SelectionRepository {
    private final JdbcTemplate db;
    private final String mode;
    private final Environment environment;

    public SelectionRepository(JdbcTemplate db, Environment env) {
        this.db=db;
        mode=env.matchesProfiles("demo")?"DEMO":env.matchesProfiles("free")?"FREE":"REAL";
        environment=env;
    }

    // A null target selects the owner's saved ids. PUT validates just its candidate.
    public List<Map<String,Object>> teams(UUID owner,Long target) {
        var source=ScheduleSource.resolve(db,environment);
        return db.query("""
            with ids as (select team_id id from favorite_team where account_id=? and ?::bigint is null
                         union all select ?::bigint where ?::bigint is not null)
            select i.id,x.* from ids i left join lateral (
              select t.name,l.id league_id,l.name league_name,s.id season_id,s.label
              from team t join participation p on p.team_id=t.id and p.active
              join season s on s.id=p.season_id join league l on l.id=s.league_id
              join season c on c.league_id=l.id and c.is_current
              where t.id=i.id and %s
                and s.start_year between c.start_year-1 and c.start_year
              order by s.start_year desc,l.id limit 1
            ) x on true order by i.id
            """.formatted(source.highlightly()?source.league()+" and s.schedule_import=c.schedule_import and exists(select from team_source ts where ts.internal_id=t.id and ts.provider='highlightly')":"t.provider=? and l.provider=t.provider"),(rs,n)->{
                String id=rs.getString(1);
                if(rs.getObject(3)==null) return unavailable(id);
                return Map.<String,Object>of("id",id,"available",true,"name",rs.getString(2),
                    "leagueId",rs.getString(3),"leagueName",rs.getString(4),
                    "seasonId",rs.getString(5),"seasonLabel",rs.getString(6));
            },owner,target,target,target,source.provider());
    }

    private Map<String,Object> unavailable(String id) {
        return Map.of("id",id,"available",false);
    }

    public List<Map<String,Object>> matches(UUID owner,Long target) {
        var source=ScheduleSource.resolve(db,environment);
        return db.query("""
            with ids as (select fixture_id id from favorite_fixture where account_id=? and ?::bigint is null
                         union all select ?::bigint where ?::bigint is not null)
            select i.id,l.id league_id,s.id season_id,h.id,h.name,a.id,a.name,f.kickoff_at,f.scheduled_date,c.id
            from ids i left join fixture f on f.id=i.id and %s
            left join season s on s.id=f.season_id left join league l on l.id=s.league_id
            left join season c on c.league_id=l.id and c.is_current and %s and s.start_year between c.start_year-1 and c.start_year
            left join team h on h.id=f.home_id left join team a on a.id=f.away_id order by i.id
            """.formatted(source.highlightly()?source.fixture():"f.provider=?",source.highlightly()?
                "s.schedule_import=c.schedule_import and exists(select from publication cat where cat.import_id=c.schedule_import and cat.provider='highlightly' and cat.scope='catalog')":"l.provider=f.provider"),(rs,n)->{
                String id=rs.getString(1);
                if(rs.getObject(10)==null) return unavailable(id);
                var item=new LinkedHashMap<String,Object>();
                item.put("id",id);
                item.put("available",true);
                item.put("leagueId",rs.getString(2));
                item.put("seasonId",rs.getString(3));
                item.put("home",new Ref(rs.getString(4),rs.getString(5)));
                item.put("away",new Ref(rs.getString(6),rs.getString(7)));
                var time=rs.getTimestamp(8);
                item.put("kickoffAt",time==null?null:time.toInstant());
                item.put("scheduledDate",rs.getObject(9,java.time.LocalDate.class));
                return item;
            },owner,target,target,target,source.provider());
    }

    Meta meta(List<Map<String,Object>> matches) {
        var source=ScheduleSource.resolve(db,environment);
        Set<String> scopes=new HashSet<>(Set.of("catalog"));
        for(var item:matches) if(item.containsKey("seasonId"))
            scopes.add(mode.equals("DEMO")?"fixtures":"fixtures:"+item.get("seasonId"));
        return db.queryForObject("""
            select count(*),min(p.confirmed_at),bool_or(exists(select from import_run r where
                r.provider=p.provider and r.scope=p.scope and r.id>p.import_id and r.status='FAILED'))
            from publication p where p.provider=? and p.scope=any(?::text[]) and %s
            """.formatted(source.published()),(rs,n)->{
                if(rs.getInt(1)!=scopes.size()) throw new vn.football.api.ApiExceptionHandler.Failure(503);
                return new Meta(mode,rs.getTimestamp(2).toInstant(),rs.getBoolean(3));
            },source.provider(),scopes.toArray(String[]::new));
    }

    List<Map<String,Object>> leagues(UUID owner,Long target) {
        var source=ScheduleSource.resolve(db,environment);
        return db.query("""
            with ids as (select league_id id from favorite_league where account_id=? and ?::bigint is null
                         union all select ?::bigint where ?::bigint is not null)
            select i.id,l.name,c.id from ids i left join league l on l.id=i.id
            left join season c on c.league_id=i.id and c.is_current and %s order by i.id
            """.formatted(source.league()),(rs,n)->rs.getObject(3)==null ? unavailable(rs.getString(1)) :
                Map.<String,Object>of("id",rs.getString(1),"available",true,"name",rs.getString(2),"seasonId",rs.getString(3)),
            owner,target,target,target,source.provider());
    }

    enum Kind { teams, matches, leagues }

    void change(UUID owner,Kind kind,long id,boolean save) {
        if(save) {
            var candidate=switch(kind) {
                case teams -> teams(owner,id);
                case matches -> matches(owner,id);
                case leagues -> leagues(owner,id);
            };
            meta(kind==Kind.matches?candidate:List.of());
            if(!Boolean.TRUE.equals(candidate.getFirst().get("available"))) throw new MissingTarget();
        }
        String target=switch(kind) {case teams -> "team"; case matches -> "fixture"; case leagues -> "league";};
        String sql=save ? "insert into favorite_%1$s(account_id,%1$s_id) values(?,?) on conflict do nothing"
                        : "delete from favorite_%1$s where account_id=? and %1$s_id=?";
        db.update(sql.formatted(target),owner,id);
    }

    static class MissingTarget extends RuntimeException {}
}
