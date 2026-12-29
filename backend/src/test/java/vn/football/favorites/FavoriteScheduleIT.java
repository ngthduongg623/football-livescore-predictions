package vn.football.favorites;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FavoriteScheduleIT extends FavoriteFixture {
    @Test void indirectSelectionAndDates() throws Exception {
        db.update("update team set name='Same' where id in (1,2)");
        save("teams/1");save("teams/2");save("matches/1");
        read(DAY).andExpect(jsonPath("$.data.matches.length()").value(3))
            .andExpect(jsonPath("$.data.matches[0].savedTeamIds.length()").value(2))
            .andExpect(jsonPath("$.data.matches[0].savedDirectly").value(true));
        remove("matches/1");
        read(DAY).andExpect(jsonPath("$.data.matches[0].savedDirectly").value(false));
        remove("teams/1");remove("teams/2");
        read(DAY).andExpect(jsonPath("$.data.matches").isEmpty());
        save("matches/3");
        read(DAY).andExpect(jsonPath("$.data.matches[0].id").value("3"));
        remove("matches/3");
        read(DAY).andExpect(jsonPath("$.data.matches").isEmpty());
        save("matches/1");
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
            new org.springframework.core.io.ClassPathResource("demo/fixtures.sql")).execute(db.getDataSource());
        read(DAY).andExpect(jsonPath("$.data.matches.length()").value(1));
        db.update("update fixture set kickoff_at='2026-12-28 18:00:00+00' where id=1");
        read(DAY).andExpect(jsonPath("$.data.matches").isEmpty());
        read(DAY.replace("28","29")).andExpect(jsonPath("$.data.matches[0].id").value("1"));
        read(DAY.replace("Asia/Ho_Chi_Minh","UTC")).andExpect(jsonPath("$.data.matches[0].id").value("1"));
    }
}
