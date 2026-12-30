package vn.football.ingestion;

import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

@Component
@Profile("real & !coverage & !free & !demo & !probe")
record RealSyncGuard(Environment env,JdbcTemplate db,PlatformTransactionManager manager,
                     JsonMapper json,SyncScheduler.Real sync) implements ApplicationRunner {
    @Override public void run(ApplicationArguments args) {
        var action=env.getProperty("football.switch.action","none");
        boolean enabled=env.getProperty("football.ingestion.enabled",Boolean.class,false);
        if (!enabled && action.equals("none")) return;
        if (env.matchesProfiles("production")) throw new IllegalStateException("READ_ONLY_PRODUCTION");
        var service=new ProviderSwitch(db,manager,json);
        if (action.equals("rollback") && !enabled) {
            service.rollback(UUID.fromString(env.getRequiredProperty("football.switch.batch")));
            return;
        }
        if (action.equals("activate") && !enabled) {
            UUID run=UUID.fromString(env.getRequiredProperty("football.coverage.run-id"));
            System.out.println("Activated batch "+service.activate(run));
            return;
        }
        if (!action.equals("none")) throw new IllegalStateException("STOP_SYNC_FIRST");
        String raw=env.getProperty("football.coverage.run-id","");
        UUID run;
        try {
            run=UUID.fromString(raw);
            if (!raw.equalsIgnoreCase(run.toString())) throw new IllegalArgumentException();
        } catch(IllegalArgumentException invalid) { throw new IllegalStateException("COVERAGE_RUN_ID_REQUIRED"); }
        UUID batch=db.queryForList("""
            select batch_id from provider_batch where status='ACTIVE' and provider='highlightly' and coverage_run_id=?
            """,UUID.class,run).stream().findFirst().orElseThrow(()->new IllegalStateException("NO_VERIFIED_BATCH"));
        sync.enable(batch);
        sync.tick();
    }
}
