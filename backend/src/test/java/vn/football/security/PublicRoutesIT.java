package vn.football.security;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import jakarta.servlet.http.Cookie;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PublicRoutesIT extends WebFixture {
    @Test void publicAccess() throws Exception {
        for (String route : new String[]{"health","leagues","matches?date=2026-12-28&tz=UTC","matches/1",
                "leagues/1/standings?seasonId=3&stageId=5","search?q=Minh","teams/1?seasonId=3",
                "players/1?seasonId=3&teamId=1","simulations",
                "simulations/goal-review/snapshot?version=1&elapsedSeconds=0&runId=11111111-1111-1111-1111-111111111111"}) {
            mvc.perform(get("/api/v1/"+route)).andExpect(status().isOk());
            mvc.perform(get("/api/v1/"+route).cookie(new Cookie("football_demo","invalid"))).andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/unknown")).andExpect(status().isForbidden());
    }

    @Test void emptyPublicationStillHealthy() throws Exception {
        var db = app.getBean(org.springframework.jdbc.core.JdbcTemplate.class);
        var tx = new org.springframework.transaction.support.TransactionTemplate(
            app.getBean(org.springframework.transaction.PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            db.update("delete from publication where scope='catalog'");
            try {
                mvc.perform(get("/api/v1/health")).andExpect(status().isOk());
                mvc.perform(get("/api/v1/leagues")).andExpect(status().isServiceUnavailable());
            } catch (Exception e) { throw new AssertionError(e); }
        });
    }

    @Test void coverageHasNoWebDependencies() {
        var failure = assertThrows(IllegalStateException.class, () ->
            new org.springframework.boot.builder.SpringApplicationBuilder(vn.football.FootballApplication.class)
                .profiles("coverage").run("--HIGHLIGHTLY_API_KEY=", "--football.report-dir="+dir,
                    "--spring.datasource.url="+pg.getJdbcUrl(),"--spring.datasource.username="+pg.getUsername(),
                    "--spring.datasource.password="+pg.getPassword(), "--auth.private-path=missing"));
        assertTrue(failure.getMessage().contains("MISSING_KEY"),failure::getMessage);
        assertTrue(java.nio.file.Files.exists(dir.resolve("coverage-report.json")));
    }
}
