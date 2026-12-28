package vn.football;

import java.time.Instant;
import java.time.OffsetDateTime;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class DatabaseIT {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:19.0");

    private ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(FootballApplication.class)
            .web(WebApplicationType.NONE).run("--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword());
    }

    @Test
    void restartPreservesSchemaAndFixture() {
        int migrations;
        try (var app = start()) {
            var db = app.getBean(JdbcTemplate.class);
            assertEquals(19, db.queryForObject("show server_version_num", Integer.class) / 10000);
            migrations = app.getBean(Flyway.class).info().applied().length;
            assertTrue(migrations >= 3);
            db.execute("""
                insert into league(provider,external_id,name,country) values ('test',1,'Cup','VN');
                insert into season(league_id,start_year,label,starts_on,ends_on)
                    values (1,2026,'2026','2026-01-01','2026-12-31');
                insert into stage(season_id,name) values(1,'Final');
                insert into team(provider,external_id,name) values('test',1,'A'),('test',2,'B');
                insert into participation values(1,1),(1,2);
                insert into fixture(provider,external_id,season_id,stage_id,home_id,away_id,status,
                    kickoff_at,home_goals,away_goals)
                values('test',1,1,1,1,2,'FINISHED','2026-01-02 00:15:00+07',0,1)
                """);
        }
        try (var app = start()) {
            var flyway = app.getBean(Flyway.class);
            flyway.validate();
            assertEquals(migrations, flyway.info().applied().length);
            var db = app.getBean(JdbcTemplate.class);
            db.queryForObject("select * from fixture", (rs, row) -> {
                assertEquals(Instant.parse("2026-01-01T17:15:00Z"),
                    rs.getObject("kickoff_at", OffsetDateTime.class).toInstant());
                assertEquals(0, rs.getObject("home_goals"));
                assertNull(rs.getObject("home_pen"));
                return true;
            });
        }
    }
}
