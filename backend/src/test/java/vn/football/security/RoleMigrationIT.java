package vn.football.security;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;

class RoleMigrationIT {
    @Test void migrateV9SnapshotWithDistinctOwners() throws Exception {
        try(var pg=new PostgreSQLContainer("postgres:19.0")){
            pg.start();
            for(String schema:List.of("public","free_archive")){
                String option=(pg.getJdbcUrl().contains("?")?"&":"?")+"currentSchema="+schema;
                var url=pg.getJdbcUrl()+option;
                Flyway.configure().dataSource(url,pg.getUsername(),pg.getPassword()).schemas(schema).target("9").load().migrate();
                var password=UUID.randomUUID().toString();
                try(var admin=pg.createConnection("");var s=admin.createStatement()){
                    s.execute("set search_path="+schema);
                    s.execute("insert into league(provider,external_id,name,country) values ('test',1,'Cup','VN')");
                    s.execute("""
                        insert into season(league_id,start_year,label,starts_on,ends_on) values(1,2026,'2026','2026-01-01','2026-12-31');
                        insert into stage(season_id,name) values(1,'Final');
                        insert into team(provider,external_id,name) values('test',1,'A'),('test',2,'B');
                        insert into participation(season_id,team_id) values(1,1),(1,2);
                        insert into fixture(provider,external_id,season_id,stage_id,home_id,away_id,status,scheduled_date)
                        values ('test',1,1,1,1,2,'SCHEDULED','2026-01-05')
                        """);
                    s.execute("create database copy_"+schema+" template "+pg.getDatabaseName());
                }
                url=pg.getJdbcUrl().replace("/"+pg.getDatabaseName(),"/copy_"+schema)+option;
                try(var admin=DriverManager.getConnection(url,pg.getUsername(),pg.getPassword());var s=admin.createStatement()){
                    s.execute("set search_path="+schema);
                    assertTrue(Files.exists(Path.of("../db/init/production/roles.sql")),"Missing V9 ownership bootstrap");
                    s.execute(Files.readString(Path.of("../db/init/production/roles.sql")));
                    for(String suffix:List.of("_web","_flyway"))
                        s.execute("alter role football_"+schema+suffix+" password '"+password+"'");
                }
                Flyway.configure().dataSource(url,"football_"+schema+"_flyway",password).schemas(schema)
                    .locations("classpath:db/migration","classpath:db/production").load().migrate();
                try(var app=DriverManager.getConnection(url,"football_"+schema+"_web",password);var s=app.createStatement()){
                    var row=s.executeQuery("select name from league");
                    assertTrue(row.next());
                    assertEquals("Cup",row.getString(1));
                    assertTrue(s.executeQuery("select 1 from fixture f join team t on t.id=f.home_id where f.id=1 and t.name='A'").next());
                    s.execute("insert into user_account(email_key) values ('test@example.org')");
                    assertThrows(SQLException.class,()->s.execute("create table forbidden(n int)"));
                    assertThrows(SQLException.class,()->s.execute("delete from flyway_schema_history"));
                    assertThrows(SQLException.class,()->s.execute("drop table user_account"));
                    if(schema.equals("public")) {
                        assertThrows(SQLException.class,()->s.execute("delete from import_run"));
                        assertThrows(SQLException.class,()->s.execute("update request_budget set used=0"));
                        assertThrows(SQLException.class,()->s.execute("select * from sync_due"));
                    }
                    if(schema.equals("free_archive"))assertThrows(SQLException.class,()->s.execute("select * from public.team"));
                }
            }
        }
    }
}
