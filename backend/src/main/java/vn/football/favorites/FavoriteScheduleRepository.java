package vn.football.favorites;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.football.api.ApiResponse;
import vn.football.matches.ScheduleRepository;
import vn.football.security.SessionRepository.Session;

@Repository
public class FavoriteScheduleRepository {
    public record Row(@JsonUnwrapped ScheduleRepository.Match match,boolean savedDirectly,List<String> savedTeamIds,String savedLeagueId) {}
    public record Day(UUID viewId,List<Row> matches,Set<String> teamIds,Set<String> matchIds,Set<String> leagueIds) {}
    private final JdbcTemplate db;
    private final ScheduleRepository schedule;

    FavoriteScheduleRepository(JdbcTemplate db,ScheduleRepository schedule) {
        this.db=db;
        this.schedule=schedule;
    }

    ApiResponse<Day> read(Session session,LocalDate date,ZoneId zone) {
        UUID owner=session.accountId();
        var result=schedule.read(date,zone,null,owner);
        var teams=new HashSet<>(db.queryForList("select team_id from favorite_team where account_id=?",String.class,owner));
        var direct=new HashSet<>(db.queryForList("select fixture_id from favorite_fixture where account_id=?",String.class,owner));
        var leagues=new HashSet<>(db.queryForList("select league_id from favorite_league where account_id=?",String.class,owner));
        var rows=result.data().stream().map(m->new Row(m,direct.contains(m.id()),
            List.of(m.home().id(),m.away().id()).stream().filter(teams::contains).toList(),leagues.contains(m.league().id())?m.league().id():null)).toList();
        return new ApiResponse<>(new Day(session.viewId(),rows,teams,direct,leagues),result.meta());
    }
}
