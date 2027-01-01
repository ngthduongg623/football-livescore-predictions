package vn.football.notifications;

import java.time.*;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import vn.football.ingestion.ImportPublisher;

final class NotificationFixtures {
    final UUID a, b;
    final long match, team, league;
    final ImportPublisher publisher;
    private final JdbcTemplate db;
    private Clock clock = Clock.fixed(Instant.parse("2026-12-28T12:00:00Z"), ZoneOffset.UTC);

    NotificationFixtures(JdbcTemplate db) {
        this.db = db;
        publisher = new ImportPublisher(db, new DataSourceTransactionManager(db.getDataSource()), "demo");
        a = account("a");
        b = account("b");
        league = id("insert into league(provider,external_id,name,country) values ('demo',1,'G','VN')");
        long season = id("insert into season(league_id,start_year,label,starts_on,ends_on) values (?,2026,'2026','2026-01-01','2026-12-31')", league);
        long stage = id("insert into stage(season_id,name) values (?,'Final')", season);
        team = id("insert into team(provider,external_id,name) values ('demo',1,'X')");
        long away = id("insert into team(provider,external_id,name) values ('demo',2,'Y')");
        db.update("insert into participation(season_id,team_id) values (?,?),(?,?)",season,team,season,away);
        match = id("""
            insert into fixture(provider,external_id,season_id,stage_id,home_id,away_id,status,kickoff_at)
            values ('demo',1,?,?,?,?,'SCHEDULED','2026-12-28 20:00+07')
            """,season,stage,team,away);
        db.update("insert into favorite_team(account_id,team_id) values (?, ?)",a,team);
        db.update("insert into favorite_fixture(account_id,fixture_id) values (?, ?)",a,match);
    }

    private UUID account(String name) {
        return db.queryForObject("insert into user_account(email_key,password_hash,verified_at) values (?,'test',now()) returning id",
            UUID.class,name+"@example.test");
    }

    private long id(String sql,Object... args) {
        return db.queryForObject(sql+" returning id", Long.class,args);
    }

    void advance(Duration by) { clock = Clock.offset(clock,by); }
    Clock clock() { return clock; }

    void publish(int score, Runnable afterUpdate) {
        long run = publisher.begin("fixtures:1");
        publisher.stage(run,1,1,"{\"home\":"+score+"}");
        publisher.publish(run,clock.instant(),pages -> {
            db.update("update fixture set status='FIRST_HALF',home_goals=?,away_goals=0,schedule_import=? where id=?",score,run,match);
            afterUpdate.run();
        });
    }
}
