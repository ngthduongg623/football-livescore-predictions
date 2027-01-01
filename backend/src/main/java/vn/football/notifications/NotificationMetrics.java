package vn.football.notifications;

import java.time.*;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.*;

@org.springframework.stereotype.Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(type=org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
public final class NotificationMetrics {
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger(NotificationMetrics.class);
    private final org.springframework.jdbc.core.JdbcTemplate db;

    NotificationMetrics(org.springframework.jdbc.core.JdbcTemplate db){this.db=db;}

    // Sample from web even when sender is offline.
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay=10000,initialDelay=10000)
    public void sample(){
        db.query("""
            select count(*),greatest(0,extract(epoch from now()-min(due_at))*1000)::bigint
            from delivery where status in ('PENDING','SENDING') and due_at<=now()
            """,rs->{LOG.info("notification pending={} oldest_ms={}",rs.getLong(1),rs.getLong(2));});
    }

    static String error(int code){
        if(code>=200 && code<300)return null;
        return switch(code){
            case 404,410 -> "gone";
            case 408 -> "timeout";
            case 429 -> "rate_limit";
            default -> code>=500?"upstream":"rejected";
        };
    }
    static void failure(String type){LOG.warn("notification error={}",type);}
    static void duplicate(){LOG.info("notification duplicate=event");}
    static void result(int code,Instant due){
        String failure=error(code);
        if(failure!=null)LOG.warn("notification queue_age_ms={} error={}",age(due),failure);
        else LOG.debug("notification queue_age_ms={} result=accepted",age(due));
    }
    private static long age(Instant t){return Math.max(0,Duration.between(t,Instant.now()).toMillis());}
    static void inbox(long start){
        committed(()->LOG.info("notification inbox_ms={}",(System.nanoTime()-start)/1000000));
    }
    public static void source(Instant timestamp,boolean duplicate){
        committed(()->LOG.info("notification source_age_ms={} duplicate_snapshot={}",
            timestamp==null?"unknown":age(timestamp),duplicate));
    }
    public static void importFailure(){
        failure("import");
    }
    private static void committed(Runnable record){
        if(!TransactionSynchronizationManager.isSynchronizationActive()){record.run();return;}
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
            @Override public void afterCommit(){record.run();}
        });
    }
}
