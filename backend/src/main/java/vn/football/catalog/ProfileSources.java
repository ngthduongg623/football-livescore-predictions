package vn.football.catalog;

import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import vn.football.api.ApiExceptionHandler.Failure;
import vn.football.api.ApiResponse.Meta;
import vn.football.ingestion.ScheduleSource;

@Component
class ProfileSources {
    private final JdbcTemplate db;
    private final Environment env;
    private final boolean demo;
    private final boolean archive;

    ProfileSources(JdbcTemplate db,Environment env) {
        this.db=db;
        this.env=env;
        archive=env.matchesProfiles("free");
        demo=env.matchesProfiles("demo");
    }

    ScheduleSource source() { return ScheduleSource.resolve(db,env); }

    static String seasons(ScheduleSource source) {
        return """
            with seasons as (
                select s.id,s.label,l.id league_id,l.name league_name from league l
                join season c on c.league_id=l.id and c.is_current
                join season s on s.league_id=l.id and s.start_year in (c.start_year,c.start_year-1)
                where %s
            )
            """.formatted(source.league());
    }

    static String team(ScheduleSource source) {
        return source.highlightly() ?
            "exists(select from team_source ts where ts.internal_id=t.id and ts.provider=?)" : "t.provider=?";
    }

    static String player(ScheduleSource source) {
        return source.highlightly() ?
            "exists(select from player_source ps where ps.internal_id=p.id and ps.provider=?)" : "p.provider=?";
    }

    boolean hasPlayers(ScheduleSource source,long season) {
        return db.queryForObject("select exists(select from publication p where provider=? and scope=? and "+
            source.published()+")",Boolean.class,source.provider(),demo?"players":"players:"+season);
    }

    Meta meta(List<Long> seasons,boolean fixtures) {
        return meta(source(),seasons,fixtures,false);
    }

    Meta meta(ScheduleSource source,List<Long> seasons,boolean fixtures,boolean allowMissingPlayers) {
        Set<String> scopes=new HashSet<>(Set.of("catalog"));
        for (long id:seasons) {
            scopes.add(demo?"players":"players:"+id);
            if (fixtures) scopes.add(demo?"fixtures":"fixtures:"+id);
        }
        return db.queryForObject("""
            select count(*),min(p.confirmed_at),bool_or(exists(select from import_run r where
              r.provider=p.provider and r.scope=p.scope and r.id>p.import_id and r.status='FAILED')),
              bool_or(p.scope='catalog'), count(*) filter (where p.scope='fixtures' or starts_with(p.scope,'fixtures:'))
            from publication p where p.provider=? and p.scope=any(?::text[]) and %s
            """.formatted(source.published()),(rs,n)->{
                boolean missing=rs.getInt(1)!=scopes.size();
                if (seasons.isEmpty() || !rs.getBoolean(4) || (missing && !allowMissingPlayers)
                        || fixtures && rs.getInt(5)!=(demo?1:seasons.size())) throw new Failure(503);
                return new Meta(demo?"DEMO":archive?"FREE":"REAL",rs.getTimestamp(2).toInstant(),missing || rs.getBoolean(3));
            },source.provider(),scopes.toArray(String[]::new));
    }
}
