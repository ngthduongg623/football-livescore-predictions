package vn.football.favorites;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.concurrent.*;
class ConcurrentSelectionIT extends FavoriteFixture {
    @Test void lastCommitWinsForOneItem() throws Exception {
        var tx=new org.springframework.transaction.support.TransactionTemplate(
            app.getBean(org.springframework.transaction.PlatformTransactionManager.class));
        var service=app.getBean(FavoritesService.class);
        var pending=new CountDownLatch(1);
        var release=new CompletableFuture<Void>();
        try(var pool=Executors.newFixedThreadPool(2)) {
            var first=pool.submit(()->tx.executeWithoutResult(status->{
                service.change(a,SelectionRepository.Kind.teams,1,true);
                pending.countDown();
                release.orTimeout(10,TimeUnit.SECONDS).join();
            }));
            assertTrue(pending.await(5,TimeUnit.SECONDS));
            var second=pool.submit(()->write(b,"DELETE","teams/1").andExpect(status().isNoContent()));
            try {
                org.awaitility.Awaitility.await().atMost(5,TimeUnit.SECONDS).until(()->
                    db.queryForObject("select exists(select from pg_stat_activity where wait_event_type='Lock' and query like '%user_account%')",Boolean.class));
            } finally { release.complete(null); }
            first.get();
            second.get();
            read("").andExpect(jsonPath("$.data.teams").isEmpty());
        }
    }

    @Test void independentCommits() throws Exception {
        try(var pool=Executors.newFixedThreadPool(2)) {
            var first=pool.submit(()->write(a,"PUT","teams/1").andExpect(status().isNoContent()));
            var second=pool.submit(()->write(b,"PUT","matches/1").andExpect(status().isNoContent()));
            first.get();second.get();
            read("").andExpect(jsonPath("$.data.matches.length()").value(1))
                .andExpect(jsonPath("$.data.teams.length()").value(1));
            remove("matches/1");
            read("").andExpect(jsonPath("$.data.matches").isEmpty());
            save("matches/1");
            read("").andExpect(jsonPath("$.data.matches.length()").value(1));
        }
    }
}
