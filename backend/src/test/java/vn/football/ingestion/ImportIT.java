package vn.football.ingestion;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.time.Instant;
import java.util.Map;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.football.catalog.CatalogImporter;
import vn.football.catalog.LeagueController;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class ImportIT {
    @Container
    static final PostgreSQLContainer pg = new PostgreSQLContainer("postgres:19.0");

    @Test
    void resumeAcrossBatchRestarts() {
        var source = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        Flyway.configure().dataSource(source).load().migrate();
        var db = new JdbcTemplate(source);
        db.update("delete from sync_cursor where provider=?",vn.football.ingestion.FootballSource.ARCHIVE);
        var budget=new java.util.concurrent.atomic.AtomicInteger();
        var client=new FootballClient(RestClient.create(),"test",2) {
            @Override public int remaining() { return budget.get(); }
        };
        var observed=new java.util.ArrayList<SyncScheduler.Scope>();
        var expected=java.util.List.of(SyncScheduler.Scope.CATALOG,SyncScheduler.Scope.PLAYERS,
            SyncScheduler.Scope.PREVIOUS_PLAYERS,SyncScheduler.Scope.MATCH_DETAILS);
        var jobs=expected.stream().map(scope->new SyncScheduler.Job(scope,()->{
            assertTrue(budget.addAndGet(-2)>=0);
            observed.add(scope);
        })).toList();
        for (int day=0;day<4;day++) {
            budget.set(2);
            var batch=new SyncScheduler(client,jobs,true);
            batch.restoreCursor(db);
            batch.runDue(Instant.EPOCH.plusSeconds(day*86400L));
        }
        assertEquals(expected,observed);
    }

    @Test
    void onlyCompleteCurrentRunCanPublish() {
        var source = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        Flyway.configure().dataSource(source).load().migrate();
        var db = new JdbcTemplate(source);
        var publisher = new ImportPublisher(db, new DataSourceTransactionManager(source));
        var time = Instant.parse("2026-01-02T00:00:00Z");
        var first = publisher.begin("test");
        publisher.stage(first, 1, 1, "[]");
        publisher.publish(first, time, pages -> db.update("insert into league(provider,external_id,name,country) values ('test',1,'A','VN')"));
        var slow = publisher.begin("test");
        assertThrows(IllegalStateException.class, () -> publisher.begin("test"));
        publisher.stage(slow, 1, 1, "[]");
        db.update("update import_run set lease_until=now() - interval '1 minute' where id=?", slow);
        var next = publisher.begin("test");
        assertThrows(IllegalStateException.class, () -> publisher.publish(slow, time, pages -> fail()));
        publisher.stage(next, 1, 2, "[1]");
        assertThrows(IllegalStateException.class, () -> publisher.publish(next, time, pages -> fail()));
        publisher.fail(next);
        var stale = publisher.begin("test");
        publisher.stage(stale, 1, 1, "[1]");
        assertThrows(IllegalStateException.class, () -> publisher.publish(stale, time.minusSeconds(1), pages -> fail()));
        publisher.fail(stale);
        var retry = publisher.begin("test");
        publisher.stage(retry, 1, 1, "[]");
        publisher.publish(retry, time, pages -> fail("duplicate"));
        var broken = publisher.begin("test");
        publisher.stage(broken, 1, 1, "[2]");
        assertThrows(IllegalStateException.class, () -> publisher.publish(broken, time, pages -> {
            db.update("update league set name='Unpublished' where provider='test'");
            throw new IllegalStateException();
        }));
        publisher.fail(broken);
        assertEquals("A", db.queryForObject("select name from league where provider='test'", String.class));
        assertEquals(1, db.queryForObject("select count(*) from publication where scope='test'", Integer.class));
    }

    @Test
    void catalogRollsForwardAndKeepsLastGoodSnapshot() {
        var source = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        Flyway.configure().dataSource(source).load().migrate();
        var db = new JdbcTemplate(source);
        var publisher = new ImportPublisher(db, new DataSourceTransactionManager(source));
        var json = new JsonMapper();
        var leagues = json.readTree(getClass().getResourceAsStream("/provider/coverage.json")).get("leagues");
        class Provider extends FootballClient {
            int year = 2026;
            boolean failed;
            boolean gap;
            int member=124;
            int reported=2;
            int budget=2;

            Provider() {
                super(RestClient.create(), "test", 100);
            }

            @Override
            public JsonNode get(String path, Map<String, ?> parameters) {
                if (path.equals("players")) {
                    if (budget==0) throw new IllegalStateException("QUOTA");
                    budget--;
                    return json.readTree("""
                        {"paging":{"current":1,"total":1},"response":[{"player":{"id":9,"name":"A"},
                        "statistics":[{"league":{"id":%s,"season":%s},"team":{"id":123}}]}]}
                        """.formatted(parameters.get("league"),parameters.get("season")));
                }
                if (path.equals("teams")) {
                    return json.readTree("""
                        {"results":%d,"response":[{"team":{"id":123,"name":"United"}},
                        {"team":{"id":%d,"name":"City"}}]}
                        """.formatted(reported,member));
                }
                String body = leagues.toString().replace("2027","2028")
                    .replace("2026","2027").replace("2025","2026");
                if (failed) body = body.replace("2027-08-01", "2027-99-99");
                if (gap) return json.createObjectNode().set("response", json.readTree(leagues.toString()
                    .replace("2025", "2024").replace("2026-05", "2025-05")));
                return json.createObjectNode().set("response", year == 2026 ? leagues : json.readTree(body));
            }
        }
        var client = new Provider();
        var catalog = new CatalogImporter(db, client, publisher, json);
        var api = new LeagueController(db, new MockEnvironment());
        assertThrows(IllegalStateException.class, () -> new DemoLoader(db).run(null));
        catalog.refresh();
        catalog.refresh();
        assertEquals(10, db.queryForObject("select count(*) from season", Integer.class));
        var before = api.leagues();
        client.gap = true;
        assertEquals("NO_PREVIOUS_SEASON", assertThrows(IllegalStateException.class, catalog::refresh).getMessage());
        var after = api.leagues();
        assertTrue(after.meta().stale());
        assertEquals(before.meta().confirmedAt(), after.meta().confirmedAt());
        assertEquals(before.data(), after.data());
        assertEquals(0, db.queryForObject("select count(*) from season where start_year=2024", Integer.class));
        client.gap = false;
        client.member=125;
        client.reported=3;
        assertThrows(IllegalStateException.class,catalog::refresh);
        assertEquals(0,db.queryForObject("select count(*) from team where external_id=125",Integer.class));
        client.reported=2;
        catalog.refresh();
        assertEquals(0,db.queryForObject("select count(*) from participation p join team t on t.id=p.team_id where p.active and t.external_id=124",Integer.class));
        client.year = 2027;
        catalog.refresh();
        assertEquals(5, db.queryForObject("select count(*) from season where is_current and start_year=2027", Integer.class));
        assertEquals(5, api.leagues().data().size());
        assertFalse(api.leagues().meta().stale());
        for (int cycle=0;cycle<6;cycle++) {
            client.budget=2;
            var players=new vn.football.catalog.PlayerImporter(db,client,publisher,json);
            boolean current=cycle<3;
            assertThrows(IllegalStateException.class,()->players.refresh(current));
        }
        assertEquals(10,db.queryForObject("select count(*) from publication where scope like 'players:%'",Integer.class));
        db.update("delete from publication where scope like 'players:%'");
        class Limited extends FootballClient {
            int remaining=2;
            int brokenLeague;
            int member=123;
            String name="Test";
            Limited() { super(RestClient.create(),"test",2); }
            @Override public int remaining() { return remaining; }
            @Override public JsonNode get(String path,Map<String,?> parameters) {
                if (remaining==0) throw new IllegalStateException("QUOTA");
                remaining--;
                int league=(int)parameters.get("league");
                int page=(int)parameters.get("page");
                if (brokenLeague==0) brokenLeague=league;
                int team=league==brokenLeague && page==2 ? 999 : member;
                return json.readTree("""
                    {"paging":{"current":%d,"total":2},"response":[{"player":{"id":%d,"name":"%s"},
                    "statistics":[{"league":{"id":%d,"season":2027},"team":{"id":%d}}]}]}
                    """.formatted(page,page+40,name,league,team));
            }
        }
        var limited=new Limited();
        for (int i=0;i<2;i++) {
            limited.remaining=2;
            var importer=new vn.football.catalog.PlayerImporter(db,limited,publisher,json);
            assertThrows(IllegalStateException.class,()->importer.refresh(true));
            assertEquals(0,limited.remaining);
            assertEquals(i,db.queryForObject("select count(*) from publication where scope like 'players:%'",Integer.class));
            assertEquals(i*2,db.queryForObject("select count(*) from player where external_id in (41,42)",Integer.class));
        }
        limited.brokenLeague=-1;
        db.update("delete from publication where scope like 'players:%'");
        assertAll(()->{
            for (int cycle=0;cycle<2;cycle++) {
                limited.remaining=9;
                var importer=new vn.football.catalog.PlayerImporter(db,limited,publisher,json);
                var batch=new SyncScheduler(limited,java.util.List.of(
                    new SyncScheduler.Job(SyncScheduler.Scope.PLAYERS,()->importer.refresh(true))),true);
                batch.restoreCursor(db);
                batch.runDue(Instant.EPOCH.plusSeconds(cycle*86400L));
                assertEquals(0,limited.remaining);
                assertEquals(4+cycle,db.queryForObject("select count(*) from publication where scope like 'players:%'",Integer.class));
                assertEquals(0,db.queryForObject("""
                    select count(*) from publication p join import_run r on r.id=p.import_id
                    where p.scope like 'players:%' and r.page_cursor<>2
                    """,Integer.class));
            }
        },()->{
            var importer=new vn.football.catalog.PlayerImporter(db,limited,publisher,json);
            limited.remaining=10;
            importer.refresh(true);
            var season=db.queryForObject("select min(id) from season where is_current",Long.class);
            String scope="players:"+season;
            var confirmed=db.queryForObject("select confirmed_at from publication where scope=?",java.sql.Timestamp.class,scope);
            db.update("update participation set active=false where season_id=? and team_id=(select id from team where external_id=123)",season);
            for (String name:java.util.List.of("Test","Changed")) {
                limited.name=name;
                limited.remaining=10;
                assertThrows(IllegalStateException.class,()->importer.refresh(true));
                assertEquals(confirmed,db.queryForObject("select confirmed_at from publication where scope=?",java.sql.Timestamp.class,scope));
                assertEquals(2,db.queryForObject("select count(*) from player_season_team b join team t on b.team_id=t.id where b.season_id=? and t.external_id=123",Integer.class,season));
            }
            limited.member=125;
            limited.remaining=10;
            importer.refresh(true);
            assertEquals(2,db.queryForObject("select count(*) from player_season_team b join team t on b.team_id=t.id where b.season_id=? and t.external_id=125",Integer.class,season));
        });
        client.failed = true;
        assertThrows(java.time.DateTimeException.class, catalog::refresh);
        assertTrue(api.leagues().meta().stale());
        assertEquals(5, api.leagues().data().size());
    }
}
