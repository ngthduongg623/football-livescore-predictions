package vn.football.favorites;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FavoritesContractIT extends FavoriteFixture {
    @Test void summaryAndMissingSource() throws Exception {
        read("").andExpect(status().isOk()).andExpect(jsonPath("$.data.teams").isEmpty())
            .andExpect(jsonPath("$.data.viewId").value(b.viewId().toString()));
        read(DAY+"&accountId=2").andExpect(status().isBadRequest());
        read("/matches?date=bad&tz=UTC").andExpect(status().isBadRequest());
        save("teams/1"); save("matches/1");
        read("").andExpect(jsonPath("$.data.teams[0].seasonLabel").exists())
            .andExpect(jsonPath("$.data.matches[0].available").value(true))
            .andExpect(jsonPath("$.meta.stale").value(false));
        db.update("insert into import_run(provider,scope,generation,lease_until,status) values ('demo','fixtures',2,now(),'FAILED')");
        read("").andExpect(jsonPath("$.meta.stale").value(true)).andExpect(jsonPath("$.meta.confirmedAt").exists());
        read(DAY).andExpect(jsonPath("$.meta.stale").value(true));
        save("matches/6");
        read("").andExpect(jsonPath("$.data.matches.length()").value(2));
        read(DAY).andExpect(jsonPath("$.data.matches.length()").value(3));
        db.update("update participation set active=false where team_id=1");
        read("").andExpect(jsonPath("$.data.teams[0].available").value(false))
            .andExpect(jsonPath("$.data.teams[0].name").doesNotExist());
        remove("teams/1");
        db.update("delete from publication where scope='fixtures'");
        read("").andExpect(status().isServiceUnavailable());
        read(DAY).andExpect(status().isServiceUnavailable());
        remove("matches/1");
    }
}
