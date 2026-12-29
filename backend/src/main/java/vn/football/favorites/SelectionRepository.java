package vn.football.favorites;

import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.football.api.ApiResponse.Meta;
import vn.football.matches.ScheduleRepository.Ref;

@Repository
public class SelectionRepository {
    private final JdbcTemplate db;
    private final String provider, mode;

    SelectionRepository(JdbcTemplate db, Environment env) {
        this.db=db;
        mode=env.matchesProfiles("demo")?"DEMO":env.matchesProfiles("free")?"FREE":"REAL";
        provider=mode.equals("DEMO")?"demo":"api-football";
    }

    // A null target selects the owner's saved ids. PUT validates just its candidate.
    List<Map<String,Object>> teams(UUID owner,Long target) {
        return db.query("""
            with ids as (select team_id id from favorite_team where account_id=? and ?::bigint is null
                         union all select ?::bigint where ?::bigint is not null)
            select i.id,x.* from ids i left join lateral (
              select t.name,l.id league_id,l.name league_name,s.id season_id,s.label
              from team t join participation p on p.team_id=t.id and p.active
              join season s on s.id=p.season_id join league l on l.id=s.league_id
              join season c on c.league_id=l.id and c.is_current
              where t.id=i.id and t.provider=? and l.provider=t.provider
                and s.start_year between c.start_year-1 and c.start_year
              order by s.start_year desc,l.id limit 1
            ) x on true order by i.id
            """,(rs,n)->{
                String id=rs.getString(1);
                if(rs.getObject(3)==null) return unavailable(id);
                return Map.<String,Object>of("id",id,"available",true,"name",rs.getString(2),
                    "leagueId",rs.getString(3),"leagueName",rs.getString(4),
                    "seasonId",rs.getString(5),"seasonLabel",rs.getString(6));
            },owner,target,target,target,provider);
    }

    private Map<String,Object> unavailable(String id) {
        return Map.of("id",id,"available",false);
    }

    List<Map<String,Object>> matches(UUID owner,Long target) {
        return db.query("""
            with ids as (select fixture_id id from favorite_fixture where account_id=? and ?::bigint is null
                         union all select ?::bigint where ?::bigint is not null)
            select i.id,l.id league_id,s.id season_id,h.id,h.name,a.id,a.name,f.kickoff_at,f.scheduled_date,c.id
            from ids i left join fixture f on f.id=i.id and f.provider=?
            left join season s on s.id=f.season_id left join league l on l.id=s.league_id and l.provider=f.provider
            left join season c on c.league_id=l.id and c.is_current and s.start_year between c.start_year-1 and c.start_year
            left join team h on h.id=f.home_id left join team a on a.id=f.away_id order by i.id
            """,(rs,n)->{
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
            },owner,target,target,target,provider);
    }

    Meta meta(List<Map<String,Object>> matches) {
        Set<String> scopes=new HashSet<>(Set.of("catalog"));
        for(var item:matches) if(item.containsKey("seasonId"))
            scopes.add(mode.equals("DEMO")?"fixtures":"fixtures:"+item.get("seasonId"));
        return db.queryForObject("""
            select count(*),min(p.confirmed_at),bool_or(exists(select from import_run r where
                r.provider=p.provider and r.scope=p.scope and r.id>p.import_id and r.status='FAILED'))
            from publication p where p.provider=? and p.scope=any(?::text[])
            """,(rs,n)->{
                if(rs.getInt(1)!=scopes.size()) throw new vn.football.api.ApiExceptionHandler.Failure(503);
                return new Meta(mode,rs.getTimestamp(2).toInstant(),rs.getBoolean(3));
            },provider,scopes.toArray(String[]::new));
    }

    void change(UUID owner,boolean team,long id,boolean save) {
        if(save) {
            var candidate=team?teams(owner,id):matches(owner,id);
            meta(team?List.of():candidate);
            if(!Boolean.TRUE.equals(candidate.getFirst().get("available"))) throw new MissingTarget();
            db.update(team?"insert into favorite_team(account_id,team_id) values(?,?) on conflict do nothing"
                :"insert into favorite_fixture(account_id,fixture_id) values(?,?) on conflict do nothing",owner,id);
        } else {
            db.update(team?"delete from favorite_team where account_id=? and team_id=?"
                :"delete from favorite_fixture where account_id=? and fixture_id=?",owner,id);
        }
    }

    static class MissingTarget extends RuntimeException {}
}
