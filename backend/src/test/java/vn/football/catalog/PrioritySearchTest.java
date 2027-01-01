package vn.football.catalog;

import java.time.Instant;
import java.util.UUID;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.football.security.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PrioritySearchTest extends WebFixture {
    @Test void prioritizeAcrossPages() throws Exception {
        var db=app.getBean(JdbcTemplate.class);
        db.update("""
            with leagues as (
                insert into league(provider,external_id,name,country)
                select 'demo',90000+n,'LeagueTest'||(100+n),'VN' from generate_series(1,21) n returning id
            )
            insert into season(league_id,start_year,label,starts_on,ends_on,is_current)
            select id,2026,'2026','2026-01-01','2026-12-31',true from leagues
            """);
        String path="/api/v1/favorites/search?q=LeagueTest";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        for(int i=0;i<2;i++){
            var id=db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values(?,'test',now()) returning id",UUID.class,"search"+i+"@example.test");
            var session=app.getBean(SessionRepository.class).issue(id,Instant.now());
            var cookie=new Cookie("football_demo",app.getBean(JwtService.class).issue(session));
            if(i==0)db.update("insert into favorite_league(account_id,league_id) select ?,id from league where name='LeagueTest121'",id);
            mvc.perform(get(path).cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.viewId").value(session.viewId().toString()))
                .andExpect(jsonPath("$.data.items.length()").value(20))
                .andExpect(jsonPath("$.data.items[0].name").value(i==0?"LeagueTest121":"LeagueTest101"));
            mvc.perform(get(path+"&page=2").cookie(cookie)).andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value(i==0?"LeagueTest120":"LeagueTest121"));
        }
        mvc.perform(get("/api/v1/search?q=LeagueTest")).andExpect(jsonPath("$.data.items[0].name").value("LeagueTest101"));
    }
}
