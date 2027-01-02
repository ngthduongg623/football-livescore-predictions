package vn.football.ingestion;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.Scheduled;
import vn.football.catalog.CatalogImporter;
import vn.football.catalog.PlayerImporter;
import vn.football.matches.FixtureImporter;
import vn.football.matches.MatchDetailImporter;
import vn.football.standings.StandingsImporter;

// Legacy job definitions remain available for archive regression tests only.
public class SyncScheduler {
    static int cost(String work) { return work.startsWith("players:")?2:1; }

    static List<String> due(java.time.Clock clock,Map<String,Instant> last,String interrupted) {
        var now=clock.instant();
        return last.keySet().stream().filter(work->{
            var interval=switch(work.split(":")[0]) {
                case "live","events" -> Duration.ofMinutes(1);
                case "catalog","previous" -> Duration.ofDays(7);
                case "missing" -> Duration.ofHours(6);
                case "detail" -> Duration.ofHours(6);
                default -> Duration.ofDays(1);
            };
            return work.equals(interrupted) || !last.get(work).plus(interval).isAfter(now);
        }).sorted(Comparator.<String>comparingInt(work->work.startsWith("live:")?-3:work.startsWith("events:")?-2:work.equals(interrupted)?-1:
                work.startsWith("players:")?1:work.startsWith("missing:")?3:work.startsWith("detail:")?2:0)
            .thenComparing(last::get).thenComparing(Comparator.naturalOrder())).toList();
    }

    @org.springframework.stereotype.Component
    @org.springframework.context.annotation.Profile("real & !coverage & !probe & !free & !demo")
    public static final class Real {
        private final HighlightlyImport input;
        private final RequestBudget budget;
        private final HighlightlySchedule schedules;
        private final MatchDetailImporter.Highlightly details;
        private final StandingsImporter.Highlightly tables;
        private final PlayerImporter.Highlightly players;
        private final java.nio.file.Path directory;
        private volatile UUID enabled;

        Real(HighlightlyImport input,RequestBudget budget,HighlightlySchedule schedules,
             MatchDetailImporter.Highlightly details,StandingsImporter.Highlightly tables,
             PlayerImporter.Highlightly players,@Value("${football.report-dir:target}") String dir) {
            this.input=input;
            this.budget=budget;
            this.schedules=schedules;
            this.details=details;
            this.tables=tables;
            this.players=players;
            directory=java.nio.file.Path.of(dir,"registrations");
        }

        void enable(UUID batch) { enabled=batch; }

        @Scheduled(fixedRate=60000)
        public synchronized void tick() {
            if (enabled==null) return;
            run(java.time.Clock.systemUTC());
        }

        void run(java.time.Clock clock) {
            var db=input.db();
            if (!db.queryForObject("select exists(select from provider_batch where batch_id=? and status='ACTIVE')",
                Boolean.class,enabled)) return;
            Map<String,Instant> last=new HashMap<>();
            var epoch=Instant.EPOCH;
            last.put("catalog",epoch);
            db.query("""
                select s.id,s.is_current from season s join publication p on p.import_id=s.schedule_import
                join import_run r on r.id=p.import_id where r.batch_id=? and p.scope='catalog'
                """,rs->{
                long id=rs.getLong(1);
                last.put((rs.getBoolean(2)?"current:":"previous:")+id,epoch);
                last.put("players:"+id,epoch);
            },enabled);
            db.query("""
                select f.id,d.confirmed_at from fixture f join publication p on p.import_id=f.schedule_import
                join import_run r on r.id=p.import_id join season s on s.id=f.season_id
                join publication cat on cat.import_id=s.schedule_import and cat.scope='catalog'
                left join publication d on d.scope='details:'||f.id and d.provider=p.provider
                    and exists(select from import_run i where i.id=d.import_id and i.batch_id=r.batch_id)
                where r.batch_id=? and f.status='FINISHED' and (d.import_id is null
                    or not exists(select from match_event where fixture_id=f.id)
                    or (select count(*) from match_stats where fixture_id=f.id and shots_on_target is not null)<2)
                """,rs->{
                var confirmed=rs.getTimestamp(2);
                last.put((confirmed==null?"detail:":"missing:")+rs.getLong(1),
                    confirmed==null?epoch:confirmed.toInstant());
            },enabled);
            // One schedule refresh per season. Keep polling live games past expected end.
            db.query("""
                select f.season_id,f.id,f.status from fixture f
                join publication p on p.import_id=f.schedule_import and p.scope='fixtures:'||f.season_id
                join import_run r on r.id=p.import_id
                where r.batch_id=? and (f.status in ('FIRST_HALF','HALF_TIME','SECOND_HALF','EXTRA_TIME','PENALTIES')
                    or (f.status='SCHEDULED' and f.kickoff_at between ?::timestamptz-interval '6 hours'
                      and ?::timestamptz+interval '30 minutes'))
                """, rs -> {
                    last.put("live:"+rs.getLong(1),epoch);
                    if(!"SCHEDULED".equals(rs.getString(3)))last.put("events:"+rs.getLong(2),epoch);
                },enabled,java.sql.Timestamp.from(clock.instant()),java.sql.Timestamp.from(clock.instant()));
            db.query("select work,checked_at from sync_due where batch_id=?",rs->{
                String key=rs.getString(1);
                if(last.containsKey(key)) last.put(key,rs.getTimestamp(2).toInstant());
            },enabled);
            String cursor=db.queryForList("""
                select next_scope from sync_cursor where provider='highlightly' and error_code='QUOTA'
                """,String.class).stream().findFirst().orElse(null);
            var now=clock.instant();
            boolean profileAttempted=false;
            for(String key:due(clock,last,cursor)) {
                if(key.startsWith("players:") && profileAttempted) continue;
                if(budget.remaining()<5+cost(key)) {
                    resume(key,now);
                    return;
                }
                try {
                    if(key.equals("catalog")) {
                        schedules.refresh(now);
                        for(String work:last.keySet()) if(work.startsWith("current:") || work.startsWith("previous:"))
                            mark(work+":schedule",now);
                    } else {
                        long id=Long.parseLong(key.split(":")[1]);
                        switch(key.split(":")[0]) {
                            case "players" -> {
                                profileAttempted=true;
                                var scope=input.season(id,false);
                                var file=directory.resolve(scope.league()+"-"+scope.year()+".json");
                                if (java.nio.file.Files.notExists(file)) players.refreshMatch(id);
                                else players.refresh(id,input.json().readTree(file.toFile()));
                            }
                            case "live" -> {
                                schedules.refreshSeason(input,id,now);
                                mark("current:"+id+":schedule",now);
                                mark("previous:"+id+":schedule",now);
                            }
                            case "events","detail","missing" -> details.refresh(id,now);
                            default -> {
                                if(!db.queryForObject("""
                                    select exists(select from sync_due where batch_id=? and work=? and checked_at>=?)
                                    """,Boolean.class,enabled,key+":schedule",java.sql.Timestamp.from(now)))
                                    schedules.refreshSeason(input,id,now);
                                tables.refresh(id,now);
                            }
                        }
                    }
                    db.update("update sync_cursor set error_code=null where provider='highlightly' and next_scope=?",key);
                } catch(Exception e) {
                    if("QUOTA".equals(e.getMessage())) {
                        resume(key,now);
                        return;
                    }
                    log.warn("Highlightly sync deferred scope={} type={}",key,e.getClass().getSimpleName());
                    if(Set.of("AUTH","MISSING_KEY","PLAN_RESTRICTION").contains(String.valueOf(e.getMessage()))) return;
                    if(key.startsWith("live:") || key.startsWith("events:")) continue;
                }
                mark(key,now);
            }
        }

        private void resume(String key,Instant now) {
            input.db().update("""
                insert into sync_cursor(provider,next_scope,error_code,data_at) values('highlightly',?,'QUOTA',?)
                on conflict(provider) do update set next_scope=excluded.next_scope,error_code='QUOTA',
                work_id=case when sync_cursor.next_scope=excluded.next_scope then sync_cursor.work_id end,
                data_at=excluded.data_at
                """,key,java.sql.Timestamp.from(now));
        }

        private void mark(String work,Instant at) {
            input.db().update("""
                insert into sync_due(batch_id,work,checked_at) values(?,?,?)
                on conflict(batch_id,work) do update set checked_at=excluded.checked_at
                """,enabled,work,java.sql.Timestamp.from(at));
        }
    }

    private static final Logger log = LoggerFactory.getLogger(SyncScheduler.class);
    // Declaration order is the dependency order for a sync cycle.
    public enum Scope {
        CATALOG(Duration.ofDays(1)),
        FIXTURES(Duration.ofHours(1)),
        STANDINGS(Duration.ofHours(1)),
        PLAYERS(Duration.ofDays(1)),
        MISSING_DETAILS(Duration.ofHours(6)),
        RECONCILE(Duration.ofDays(1)),
        PREVIOUS_SEASON(Duration.ofDays(7)),
        PREVIOUS_STANDINGS(Duration.ofDays(7)),
        PREVIOUS_PLAYERS(Duration.ofDays(7)),
        MATCH_DETAILS(Duration.ofHours(1));

        private final Duration interval;

        Scope(Duration interval) {
            this.interval = interval;
        }
    }

    public record Job(Scope scope, Runnable action) {}

    @Bean
    static Job catalogSync(CatalogImporter catalog) {
        return new Job(Scope.CATALOG, catalog::refresh);
    }

    @Bean
    static Job currentFixtures(FixtureImporter importer) {
        return new Job(Scope.FIXTURES, () -> importer.refresh(true));
    }

    @Bean
    static Job previousFixtures(FixtureImporter importer) {
        return new Job(Scope.PREVIOUS_SEASON, () -> importer.refresh(false));
    }

    @Bean
    static Job matchDetails(MatchDetailImporter importer) {
        return new Job(Scope.MATCH_DETAILS, importer::refresh);
    }

    @Bean
    static Job currentStandings(StandingsImporter importer) {
        return new Job(Scope.STANDINGS, () -> importer.refresh(true));
    }

    @Bean
    static Job previousStandings(StandingsImporter importer) {
        return new Job(Scope.PREVIOUS_STANDINGS, () -> importer.refresh(false));
    }

    @Bean
    static Job players(PlayerImporter importer) {
        return new Job(Scope.PLAYERS, () -> importer.refresh(true));
    }

    @Bean
    static Job previousPlayers(PlayerImporter importer) {
        return new Job(Scope.PREVIOUS_PLAYERS, () -> importer.refresh(false));
    }

    private final FootballClient client;
    private final List<Job> jobs;
    private final boolean batch;
    private final Map<Scope, Instant> next = new EnumMap<>(Scope.class);
    private Instant retryAfter = Instant.MIN;
    private boolean attempted;
    private int cursor;
    private JdbcTemplate db;

    @Autowired
    void restoreCursor(JdbcTemplate jdbc) {
        db=jdbc;
        var saved=db.queryForList("select next_scope from sync_cursor where provider=?",
            String.class,vn.football.ingestion.FootballSource.ARCHIVE);
        for (int i=0;i<jobs.size();i++) {
            if (saved.contains(jobs.get(i).scope().name())) cursor=i;
        }
    }

    private void resumeAt(int index) {
        cursor=index%jobs.size();
        if (db!=null) db.update("""
            insert into sync_cursor(provider,next_scope) values(?,?)
            on conflict(provider) do update set next_scope=excluded.next_scope
            """,vn.football.ingestion.FootballSource.ARCHIVE,jobs.get(cursor).scope().name());
    }

    public SyncScheduler(FootballClient client, List<Job> jobs,
                         @Value("${football.ingestion.batch:false}") boolean batch) {
        this.client = client;
        this.jobs = jobs.stream().sorted(Comparator.comparing(Job::scope)).toList();
        this.batch = batch;
    }

    @Scheduled(fixedDelay = 60000)
    public void tick() {
        runDue(Instant.now());
    }

    synchronized void runDue(Instant now) {
        if ((batch && attempted) || now.isBefore(retryAfter)) return;
        attempted = true;
        if (jobs.isEmpty() || client.remaining()<=0) return;
        int start=cursor;
        for (int offset=0;offset<jobs.size();offset++) {
            int index=(start+offset)%jobs.size();
            Job job=jobs.get(index);
            if (now.isBefore(next.getOrDefault(job.scope(), Instant.MIN))) continue;
            if (client.remaining()<=0 || (job.scope()==Scope.MATCH_DETAILS && client.remaining()<2)) {
                resumeAt(index);
                return;
            }
            try {
                job.action().run();
                next.put(job.scope(), now.plus(job.scope().interval));
                log.info("Sync completed scope={} remaining={}", job.scope(), client.remaining());
            } catch (RuntimeException failure) {
                log.warn("Sync failed scope={} type={} remaining={}", job.scope(),
                    failure.getClass().getSimpleName(), client.remaining());
                var retry=now.plus(Duration.ofHours(1));
                // A local rejection on the last request also stops this batch, but only
                // a provider quota interruption preserves the season's turn in PlayerImporter.
                boolean quota="QUOTA".equals(failure.getMessage());
                boolean exhausted=quota || client.remaining()<=0;
                if (exhausted || FootballClient.stopsSync(failure)) {
                    retryAfter=retry;
                    resumeAt(exhausted && job.scope()!=Scope.CATALOG ? index+1 : index);
                    return;
                }
                next.put(job.scope(),retry);
            }
        }
        if (cursor!=0) resumeAt(0);
    }
}
