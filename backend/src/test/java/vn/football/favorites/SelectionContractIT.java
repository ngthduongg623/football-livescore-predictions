package vn.football.favorites;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
class SelectionContractIT extends FavoriteFixture {
    @Test void onlyOwnerCanWrite() throws Exception {
        mvc.perform(get(ROOT)).andExpect(status().isUnauthorized());
        for (String path : new String[]{"teams","matches"}) {
            mvc.perform(put(ROOT+"/"+path+"/1").cookie(cookie(a))).andExpect(status().isForbidden());
            write(a,"PUT",path+"/1?accountId=x").andExpect(status().isBadRequest());
            write(a,"PUT",path+"/999999").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("TARGET_NOT_FOUND"));
            save(path+"/1");save(path+"/1");remove(path+"/1");remove(path+"/1");
        }
        write(a,"PUT","matches/sim-1").andExpect(status().isBadRequest());
    }
}
