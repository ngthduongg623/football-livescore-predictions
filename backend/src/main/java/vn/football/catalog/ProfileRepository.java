package vn.football.catalog;

import java.util.*;
import vn.football.ingestion.ScheduleSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;
import vn.football.api.ApiExceptionHandler.Failure;
import vn.football.api.ApiResponse;
import vn.football.matches.FormService;
import vn.football.matches.FormService.Game;
import vn.football.matches.ScheduleRepository;
import vn.football.matches.ScheduleRepository.*;

@Repository
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class ProfileRepository {
    private final JdbcTemplate db;
    private final ProfileSources sources;

    public ProfileRepository(JdbcTemplate db,ProfileSources sources) {
        this.db=db;
        this.sources=sources;
    }

    record Member(String id,String name,String position) {}
    record Context(Ref team,Ref league,String season) {}
    record Team(Ref team,Ref league,String seasonId,String season,List<Member> squad,boolean squadPartial,
                List<Match> upcoming,List<Match> results,FormService.Form form) {}
    record Player(Ref player,Ref team,Ref league,String seasonId,String season,String position,
                  Integer appearances,Integer goals,Integer assists,List<Ref> teams) {}

    private Context context(ScheduleSource source,long team,long season,boolean teamPage) {
        if (teamPage && !db.queryForObject("select exists(select from team t where id=? and "+ProfileSources.team(source)+")",
                Boolean.class,team,source.provider())) throw new Failure(404);
        return db.query(ProfileSources.seasons(source)+"""
            select t.id,t.name,s.league_id,s.league_name,s.label from seasons s
            join participation p on p.season_id=s.id join team t on t.id=p.team_id
            where t.id=? and s.id=? and %s and p.active
            """.formatted(ProfileSources.team(source)),(rs,n)->new Context(new Ref(rs.getString(1),rs.getString(2)),
            new Ref(rs.getString(3),rs.getString(4)),rs.getString(5)),source.provider(),team,season,source.provider())
            .stream().findFirst().orElseThrow(()->new Failure(400));
    }

    public ApiResponse<Team> team(long id,long season) {
        var source=sources.source();
        var c=context(source,id,season,true);
        var meta=sources.meta(source,List.of(season),true,true);
        var squad=!sources.hasPlayers(source,season) ? null : db.query("""
            select p.id,p.name,b.position from player_season_team b join player p on p.id=b.player_id
            where b.team_id=? and b.season_id=? and %s order by p.name,p.id
            """.formatted(ProfileSources.player(source)),(rs,n)->new Member(rs.getString(1),rs.getString(2),rs.getString(3)),id,season,source.provider());
        var games=db.query("""
            select f.*,s.league_id,l.name league_name,h.name home_name,a.name away_name
            from fixture f join season s on s.id=f.season_id join league l on l.id=s.league_id
            join team h on h.id=f.home_id join team a on a.id=f.away_id
            where %s and f.season_id=? and ? in (f.home_id,f.away_id)
              and f.status in ('SCHEDULED','POSTPONED','FINISHED')
            order by case when f.status='FINISHED' then coalesce(f.finished_at,f.kickoff_at) end desc nulls last,
                case when f.status='FINISHED' then f.id end desc,
                coalesce(f.kickoff_at,f.scheduled_date::timestamp at time zone 'UTC'),f.id
            """.formatted(source.highlightly()?source.fixture():"f.provider=?"),(rs,n)->{
                var end=rs.getTimestamp("finished_at");
                return new Game(ScheduleRepository.match(rs),end==null?null:end.toInstant());
            },source.provider(),season,id);
        var results=games.stream().filter(g->g.match().status().equals("FINISHED")).toList();
        var upcoming=games.stream().map(Game::match).filter(m->!m.status().equals("FINISHED")).toList();
        FormService.Form form;
        try {
            form=FormService.calculate(c.team.id(),results);
        } catch (IllegalStateException missingResult) {
            throw new Failure(503);
        }
        boolean partial=squad!=null && "highlightly".equals(source.provider()) && db.queryForObject("""
            select exists(select from publication p join import_run r on r.id=p.import_id
            where p.provider='highlightly' and p.scope=? and r.squad_partial)
            """,Boolean.class,"players:"+season);
        return new ApiResponse<>(new Team(c.team,c.league,""+season,c.season,squad,partial,upcoming,
            results.stream().map(Game::match).toList(),form),meta);
    }

    public ApiResponse<Player> player(long id,long season,long team) {
        var source=sources.source();
        var player=db.query("select id,name from player p where id=? and "+ProfileSources.player(source),
            (rs,n)->new Ref(rs.getString(1),rs.getString(2)),id,source.provider())
            .stream().findFirst().orElseThrow(()->new Failure(404));
        var c=context(source,team,season,false);
        var meta=sources.meta(source,List.of(season),false,false);
        var teams=db.query("""
            select t.id,t.name from player_season_team b join team t on t.id=b.team_id
            join participation a on a.season_id=b.season_id and a.team_id=t.id and a.active
            where player_id=? and b.season_id=? and %s order by t.name,t.id
            """.formatted(ProfileSources.team(source)),(rs,n)->new Ref(rs.getString(1),rs.getString(2)),id,season,source.provider());
        var data=db.query("""
            select position,appearances,goals,assists from player_season_team
            where player_id=? and season_id=? and team_id=?
            """,(rs,n)->new Player(player,c.team,c.league,""+season,c.season,rs.getString(1),
            rs.getObject(2,Integer.class),rs.getObject(3,Integer.class),rs.getObject(4,Integer.class),teams),
            id,season,team).stream().findFirst().orElseThrow(()->new Failure(400));
        return new ApiResponse<>(data,meta);
    }
}
