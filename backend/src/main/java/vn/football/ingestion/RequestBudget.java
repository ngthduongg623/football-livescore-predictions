package vn.football.ingestion;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class RequestBudget {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final int limit;
    private static final int RESERVE=5;

    public RequestBudget(JdbcTemplate db,PlatformTransactionManager manager,
                         @Value("${football.ingestion.daily-limit:100}") int limit) {
        this.db=db;
        this.limit=Math.min(limit,100);
        tx=new TransactionTemplate(manager);
        // A rolled-back import must never refund a request already sent.
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public record Snapshot(Instant checkedAt, int localLimit, int used24h, int usedTodayVN,
                           Integer providerBound, Instant observedAt, Instant retryAfter,
                           int reserve, int remaining, int spendable) {}

    // A local bound is not a fresh provider reading. Never make a request just to count requests.
    public Snapshot snapshot() {
        return db.queryForObject("""
            select now(),(select count(*) from unnest(request_times) t where t>now()-interval '24 hours'),
                (select count(*) from unnest(request_times) t where (t at time zone 'Asia/Ho_Chi_Minh')::date
                    =(now() at time zone 'Asia/Ho_Chi_Minh')::date),
                case when observed_at>now()-interval '24 hours' then remaining end,observed_at,retry_after
            from (values(1)) seed(n) left join request_budget
                on provider='highlightly' and quota_window='24h'
            """,(rs,n)->{
                Instant now=rs.getTimestamp(1).toInstant();
                int used=rs.getInt(2);
                Integer bound=rs.getObject(4,Integer.class);
                Timestamp observed=rs.getTimestamp(5), retry=rs.getTimestamp(6);
                int left=retry!=null && retry.toInstant().isAfter(now)?0:
                    Math.max(0,Math.min(limit-used,bound==null?limit:bound));
                return new Snapshot(now,limit,used,rs.getInt(3),bound,
                    observed==null?null:observed.toInstant(),retry==null?null:retry.toInstant(),
                    RESERVE,left,Math.max(0,left-RESERVE));
            });
    }

    public int remaining() { return snapshot().remaining(); }

    public void reserve() {
        tx.executeWithoutResult(status -> {
            db.update("""
                insert into request_budget(provider,quota_window)
                values('highlightly','24h') on conflict do nothing
                """);
            db.queryForObject("""
                select used from request_budget where provider='highlightly' and quota_window='24h' for update
                """, Integer.class);
            int changed=db.update("""
                with recent as (
                    select array(select t from unnest(request_times) t
                                 where t>statement_timestamp()-interval '24 hours') times,
                           case when observed_at>statement_timestamp()-interval '24 hours' then remaining end available
                    from request_budget where provider='highlightly' and quota_window='24h'
                )
                update request_budget b set request_times=array_append(times,statement_timestamp()),
                       used=cardinality(times)+1, remaining=available-1
                from recent where provider='highlightly' and quota_window='24h'
                and (retry_after is null or retry_after<=statement_timestamp())
                and least(?-cardinality(times),available)>?
                """,limit,RESERVE);
            if(changed!=1) throw new IllegalStateException("QUOTA");
        });
    }

    public void observe(Integer remaining, Instant retryAfter) {
        if(remaining==null && retryAfter==null) return;
        tx.executeWithoutResult(status -> db.update("""
            update request_budget set remaining=least(remaining,?::int),
                observed_at=case when ?::int is null then observed_at else clock_timestamp() end,
                retry_after=greatest(retry_after,?::timestamptz)
            where provider='highlightly' and quota_window='24h'
            """, remaining,remaining,retryAfter==null?null:Timestamp.from(retryAfter)));
    }
}
