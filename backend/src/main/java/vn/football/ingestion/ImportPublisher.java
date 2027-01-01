package vn.football.ingestion;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ImportPublisher {
    private final String provider;
    private final JdbcTemplate db;
    private final TransactionTemplate transaction;

    @org.springframework.beans.factory.annotation.Autowired
    public ImportPublisher(JdbcTemplate db, PlatformTransactionManager manager,
                           org.springframework.core.env.Environment env) {
        this(db, manager, env.matchesProfiles("real","probe","coverage") && !env.matchesProfiles("free")
                ? FootballSource.HIGHLIGHTLY : FootballSource.ARCHIVE);
    }

    public ImportPublisher(JdbcTemplate db, PlatformTransactionManager manager) {
        this(db, manager, FootballSource.ARCHIVE);
    }

    public ImportPublisher(JdbcTemplate db, PlatformTransactionManager manager, String provider) {
        this.provider = java.util.Objects.requireNonNull(provider);
        this.db = db;
        this.transaction = new TransactionTemplate(manager);
    }

    /** Publish related groups together, including rollback on the last group. */
    public void atomic(Runnable action) {
        transaction.executeWithoutResult(status -> action.run());
    }

    public long begin(String scope) {
        return transaction.execute(status -> {
            db.queryForObject("select pg_advisory_xact_lock(hashtext(?))", Object.class, provider + ":" + scope);
            db.update("""
                update import_run set status='FAILED', error_code='EXPIRED', completed_at=now()
                where provider=? and scope=? and status='RUNNING' and lease_until <= clock_timestamp()
                """, provider, scope);
            if (db.queryForObject("select exists(select from import_run where provider=? and scope=? and status='RUNNING')",
                    Boolean.class, provider, scope)) throw new IllegalStateException("IMPORT_BUSY");
            discardOldPages(scope);
            return db.queryForObject("""
                insert into import_run(provider,scope,generation,lease_until,status)
                select ?,?,coalesce(max(generation),0)+1,clock_timestamp()+interval '5 minutes','RUNNING'
                from import_run where provider=? and scope=? returning id
                """, Long.class, provider, scope, provider, scope);
        });
    }

    public void stage(long run, int page, int total, String payload) {
        transaction.executeWithoutResult(status -> {
            int changed = db.update("""
                update import_run set page_cursor=?,total_pages=?,lease_until=clock_timestamp()+interval '5 minutes'
                where id=? and provider=? and status='RUNNING' and lease_until>clock_timestamp()
                and page_cursor=? and (total_pages is null or total_pages=?)
                """, page, total, run, provider, page - 1, total);
            if (changed != 1 || page > total) throw new IllegalStateException("INVALID_PAGE");
            db.update("insert into import_page(import_id,page,payload) values (?,?,?::jsonb)", run, page, payload);
        });
    }

    // Call inside publishChecked so a catalog refresh cannot retire these teams mid-publication.
    public java.util.Set<Long> activeTeamIds(long season) {
        if (FootballSource.HIGHLIGHTLY.equals(provider)) return new java.util.HashSet<>(db.queryForList("""
            select s.external_id from participation p join team_source s on s.internal_id=p.team_id
            where p.season_id=? and p.active and s.provider=? for share of p
            """, Long.class, season, provider));
        return new java.util.HashSet<>(db.queryForList("""
            select t.external_id from participation p join team t on p.team_id=t.id
            where p.season_id=? and p.active and t.provider=? for share of p
            """,Long.class,season,provider));
    }

    public void publish(long run, Instant sourceUpdated, Consumer<List<String>> apply) {
        publishChecked(run,sourceUpdated,(pages,duplicate) -> {
            if (!duplicate) apply.accept(pages);
        });
    }

    // Check dependencies inside the publication transaction even when the payload is unchanged.
    public void publishChecked(long run, Instant sourceUpdated,
                               java.util.function.BiConsumer<List<String>,Boolean> checkAndApply) {
        publishChecked(run,sourceUpdated,()->{},checkAndApply);
    }

    // Lock the owning fixture before the publication, in the same order as an update to its score.
    public void publishChecked(long run,Instant sourceUpdated,Runnable lockContext,
                               java.util.function.BiConsumer<List<String>,Boolean> checkAndApply) {
        transaction.executeWithoutResult(status -> {
            lockContext.run();
            var scope = db.queryForList("""
                select scope from import_run r where id=? and provider=? and status='RUNNING' and lease_until>clock_timestamp()
                and page_cursor=total_pages and not exists (select 1 from import_run newer
                    where newer.provider=r.provider and newer.scope=r.scope and newer.generation>r.generation) for update
                """, String.class, run, provider);
            if (scope.isEmpty()) throw new IllegalStateException("INCOMPLETE_OR_EXPIRED");
            var previous = db.queryForList("""
                select import_id,source_updated_at from publication where provider=? and scope=? for update
                """, provider, scope.getFirst());
            List<String> pages = pages(run);
            boolean duplicate = false;
            if (!previous.isEmpty()) {
                var last = previous.getFirst();
                Timestamp timestamp = (Timestamp) last.get("source_updated_at");
                if (timestamp != null && sourceUpdated != null && sourceUpdated.isBefore(timestamp.toInstant())) {
                    throw new IllegalStateException("OLDER_SOURCE");
                }
                duplicate = pages.equals(pages((Long) last.get("import_id")));
            }
            checkAndApply.accept(pages,duplicate);
            int updated = db.update("""
                update import_run set status='SUCCEEDED', completed_at=clock_timestamp()
                where id=? and lease_until>clock_timestamp()
                """, run);
            if (updated != 1) throw new IllegalStateException("EXPIRED");
            db.update("""
                insert into publication(provider,scope,import_id,fetched_at,source_updated_at,confirmed_at)
                select ?,?,?,max(fetched_at),?,clock_timestamp() from import_page where import_id=?
                on conflict (provider,scope) do update set import_id=excluded.import_id,
                fetched_at=excluded.fetched_at, confirmed_at=excluded.confirmed_at,
                source_updated_at=coalesce(excluded.source_updated_at,publication.source_updated_at)
                """, provider, scope.getFirst(), run, sourceUpdated == null ? null : Timestamp.from(sourceUpdated), run);
            new vn.football.notifications.EventDiff(db).capture(provider,scope.getFirst(),run);
            vn.football.notifications.NotificationMetrics.source(sourceUpdated,duplicate);
            discardOldPages(scope.getFirst());
        });
    }

    private List<String> pages(long run) {
        return db.queryForList("select payload::text from import_page where import_id=? order by page",
            String.class, run);
    }

    private void discardOldPages(String scope) {
        db.update("""
            delete from import_page p using import_run r where p.import_id=r.id and r.provider=? and r.scope=?
            and r.status <> 'RUNNING' and not exists(select from publication where import_id=r.id)
            """, provider, scope);
    }

    public void fail(long run) {
        fail(run,null);
    }

    public void fail(long run,RuntimeException failure) {
        vn.football.notifications.NotificationMetrics.importFailure();
        String error = "IMPORT_FAILED";
        if (failure!=null && FootballSource.HIGHLIGHTLY.equals(provider)) {
            error = switch (String.valueOf(failure.getMessage())) {
                case "QUOTA","MISSING_KEY","AUTH","PLAN_RESTRICTION","BAD_REQUEST","TIMEOUT","UPSTREAM",
                     "OLDER_SOURCE","BATCH_CHANGED" -> failure.getMessage();
                default -> "INVALID_DATA";
            };
        } else if (failure!=null && "QUOTA".equals(failure.getMessage())) error = "QUOTA";
        db.update("""
            update import_run set status='FAILED',error_code=?,completed_at=now()
            where id=? and provider=? and status='RUNNING'
            """, error,run,provider);
    }
}
