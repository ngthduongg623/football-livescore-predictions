package vn.football.security;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.postgresql.PostgreSQLContainer;

class SchemaIT {
    @Test void upgradeAndFreshSchemas() {
        try (var pg = new PostgreSQLContainer("postgres:19.0").withDatabaseName("football")) {
            pg.start();
            var ds = new DriverManagerDataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());
            var db = new JdbcTemplate(ds);
            db.execute("create database football_demo");
            Flyway.configure().dataSource(ds).target("9").load().migrate();
            db.execute("insert into team(provider,external_id,name) values('sample',1,'X')");
            Flyway.configure().dataSource(ds).load().migrate();
            assertEquals(1L, db.queryForObject("select id from team where name='X'",Long.class));
            db.execute("insert into user_account(email_key) values('a@example.test')");
            assertThrows(DataIntegrityViolationException.class, () ->
                db.execute("insert into user_account(email_key) values('a@example.test')"));
            assertThrows(DataIntegrityViolationException.class, () ->
                db.execute("insert into favorite_team(account_id,team_id) select id,999 from user_account"));
            assertNotNull(db.queryForObject("select to_regclass('one_active_code')",String.class));
            Flyway.configure().dataSource(ds).schemas("free_archive").load().migrate();
            assertEquals(0,db.queryForObject("select count(*) from free_archive.user_account",Integer.class));
            var demo = new DriverManagerDataSource(pg.getJdbcUrl().replace("/football","/football_demo"),pg.getUsername(),pg.getPassword());
            Flyway.configure().dataSource(demo).load().migrate();
            assertEquals(0,new JdbcTemplate(demo).queryForObject("select count(*) from user_account",Integer.class));
        }
    }
}
