package vn.football.catalog;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;
import vn.football.api.ApiResponse;
import vn.football.matches.ScheduleRepository.Ref;

@Repository
public class SearchRepository {
    private final JdbcTemplate db;
    private final ProfileSources sources;

    public SearchRepository(JdbcTemplate db,ProfileSources sources) {
        this.db=db;
        this.sources=sources;
    }

    record Item(String type,String id,String name,String leagueId,String leagueName,String seasonId,
                String season,Ref team,String position) {}
    record Page(List<Item> items,int page,long total,List<String> missingPlayerSeasons) {}

    private static final String PUBLISHED="""
        exists(select from publication pub where pub.provider=t.provider and
            pub.scope=case when t.provider='demo' then 'players' else 'players:'||s.id end)
        """;

    private static final String MATCHES=ProfileSources.SEASONS+"""
        , candidates(kind,id,name,league_id,league_name,season_id,label,team_id,team_name,pos) as (
            select distinct 'LEAGUE',league_id,league_name,league_id,league_name,null::bigint,null::text,
                null::bigint,null::text,null::text from seasons
            union all
            select 'TEAM',t.id,t.name,s.league_id,s.league_name,s.id,s.label,t.id,t.name,null
            from seasons s join participation p on p.season_id=s.id join team t on t.id=p.team_id where t.provider=? and p.active
            union all
            select 'PLAYER',p.id,p.name,s.league_id,s.league_name,s.id,s.label,t.id,t.name,b.position
            from seasons s join player_season_team b on b.season_id=s.id
            join player p on p.id=b.player_id join team t on t.id=b.team_id
            join participation a on a.team_id=t.id and a.season_id=s.id and a.active
            where p.provider=? and t.provider=? and
        """+PUBLISHED+") ";
    private static final String FILTER=" from candidates where strpos(lower(name),lower(?))>0 ";

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public ApiResponse<Page> read(String query,int page,int size) {
        String p=sources.provider;
        var meta=sources.meta(db.queryForList(ProfileSources.SEASONS+"select id from seasons",Long.class,p),false,true);
        var missing=db.queryForList(ProfileSources.SEASONS+"""
            select s.league_name||' '||s.label from seasons s join league t on t.id=s.league_id where not
            """+PUBLISHED+" order by 1",String.class,p);
        long total=db.queryForObject(MATCHES+"select count(*)"+FILTER,Long.class,p,p,p,p,query);
        var rows=db.query(MATCHES+"select *"+FILTER+"order by name,kind,id,team_id,season_id limit ? offset ?",
            (rs,n)->new Item(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),
                rs.getString(6),rs.getString(7),rs.getString(8)==null?null:new Ref(rs.getString(8),rs.getString(9)),
                rs.getString(10)),p,p,p,p,query,size,(page-1L)*size);
        return new ApiResponse<>(new Page(rows,page,total,missing),meta);
    }
}
