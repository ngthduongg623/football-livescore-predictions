package vn.football.favorites;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.football.api.ApiResponse;
import vn.football.security.SessionRepository;
import vn.football.security.SessionRepository.Session;

@Service
public class FavoritesService {
    private final SelectionRepository selections;
    private final FavoriteScheduleRepository schedule;
    private final SessionRepository sessions;

    FavoritesService(SelectionRepository selections,FavoriteScheduleRepository schedule,SessionRepository sessions) {
        this.selections=selections;
        this.schedule=schedule;
        this.sessions=sessions;
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public ApiResponse<?> summary(Session session) {
        var matches=selections.matches(session.accountId(),null);
        return new ApiResponse<>(Map.of("viewId",session.viewId(),"teams",selections.teams(session.accountId(),null),
            "leagues",selections.leagues(session.accountId(),null),"matches",matches),selections.meta(matches));
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public ApiResponse<?> day(Session session,LocalDate date,ZoneId zone) {
        return schedule.read(session,date,zone);
    }

    @Transactional
    public void change(Session session,SelectionRepository.Kind kind,long id,boolean save) {
        var current=sessions.lockCurrent(session);
        selections.change(current.accountId(),kind,id,save);
    }
}
