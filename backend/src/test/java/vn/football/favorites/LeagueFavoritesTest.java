package vn.football.favorites;
import org.junit.jupiter.api.Test;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LeagueFavoritesTest extends FavoriteFixture {
    @Test void leagueAcrossSessions() throws Exception {
        db.update("update league set name='Cùng tên' where id in (1,2)");
        save("leagues/1");save("leagues/1");save("matches/1");
        read("").andExpect(jsonPath("$.data.leagues.length()").value(1));
        read(DAY).andExpect(jsonPath("$.data.matches.length()").value(3)).andExpect(jsonPath("$.data.leagueIds[0]").value("1"))
            .andExpect(jsonPath("$.data.matches[0].savedLeagueId").value("1"));
        write(a,"PUT","leagues/999999").andExpect(status().isNotFound());
        db.update("update season set is_current=false where league_id=1");
        read("").andExpect(jsonPath("$.data.leagues[0].available").value(false));
        remove("leagues/1");remove("leagues/1");
        read("").andExpect(jsonPath("$.data.leagues").isEmpty());
    }
}
