package vn.football.ingestion;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static vn.football.ingestion.CoverageGate.require;

/** The allow-list intentionally excludes auth, favorites, quotas and Flyway metadata. */
public final class ProviderSwitch {
    private static final List<String> TABLES=List.of("import_run","import_page","league","team","player",
        "league_source","team_source","player_source","season","season_evidence","stage","participation",
        "fixture","fixture_source","fixture_kickoff_history","club_alias","match_event","match_stats",
        "table_snapshot","table_row","player_season_team","roster_evidence","sync_cursor","publication");
    private static final Set<String> RETAIN=Set.of("league","team","player","fixture","season","stage","participation","import_run");
    private static final Set<String> SEQUENCES=Set.of("league","team","player","fixture","season","stage","import_run","table_snapshot");
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final CoverageGate gate;
    private final JsonMapper json;

    public ProviderSwitch(JdbcTemplate db,PlatformTransactionManager manager,JsonMapper json) {
        this.db=db;
        tx=new TransactionTemplate(manager);
        this.json=json;
        gate=new CoverageGate(json);
    }

    private static String stage(UUID batch) { return "hly_stage_"+batch.toString().replace("-",""); }
    private static String backup(UUID batch) { return "hly_before_"+batch.toString().replace("-",""); }

    private void lock() {
        require("public".equals(db.queryForObject("select current_schema()",String.class)));
        db.execute("lock table provider_batch,"+String.join(",",TABLES)+" in share row exclusive mode");
        require(!db.queryForObject("select exists(select from import_run where status='RUNNING' and lease_until>now())",Boolean.class));
    }

    // Detect any drift, including an ID or a row changed without a new publication.
    private String version(String schema) {
        var values=new ArrayList<String>();
        for(String name:TABLES) values.add(db.queryForObject("select coalesce(md5(string_agg(h,'' order by h)),'-') "+
            "from (select md5(to_jsonb(t)::text) h from "+schema+"."+name+" t) q",String.class));
        return gate.config.toString()+String.join("/",values);
    }

    private void advance(String schema,String name) {
        String target=schema+"."+name;
        db.execute("select setval(pg_get_serial_sequence('"+target+"','id'),coalesce(max(id),1),max(id) is not null) from "+target);
    }

    private void copy(String schema,boolean workspace) {
        db.execute("create schema "+schema);
        for(String name:TABLES) {
            if (workspace) {
                db.execute("create table "+schema+"."+name+" (like public."+name+" including all)");
                db.execute("insert into "+schema+"."+name+" overriding system value select * from public."+name);
                if (SEQUENCES.contains(name)) advance(schema,name);
            } else db.execute("create table "+schema+"."+name+" as table public."+name);
        }
    }

    void prepare(UUID batch) {
        tx.executeWithoutResult(status->{
            lock();
            String schema=stage(batch);
            copy(schema,true);
            for(String name:List.of("provider_batch","roster_work","roster_checkpoint"))
                db.execute("create table "+schema+"."+name+" (like public."+name+" including all)");
            // LIKE excludes triggers. Reuse the public rules with the workspace search path.
            for(String table:List.of("fixture","match_event","match_stats","table_row")) {
                for(String definition:db.queryForList("""
                    select pg_get_triggerdef(oid) from pg_trigger
                    where tgrelid=to_regclass(?) and not tgisinternal
                    """,String.class,"public."+table)) {
                    String target=" ON "+schema+"."+table+" ";
                    String ddl=definition.replace(" ON public."+table+" ",target).replace(" ON "+table+" ",target);
                    require(ddl.contains(target));
                    db.execute(ddl);
                }
            }
            db.update("insert into "+schema+".provider_batch(batch_id,provider,status) values(?,'highlightly','PREPARING')",batch);
            db.update("insert into coverage_generation(batch_id,base_version,state) values(?,?,'OPEN')",batch,version("public"));
        });
    }

    record Work(Connection connection,JdbcTemplate db,DataSourceTransactionManager manager) implements AutoCloseable {
    @Override
    @SuppressWarnings("ConvertToTryWithResources")
        public void close() throws SQLException {
            try { connection.setSchema("public"); } finally { connection.close(); }
        }
    }

    void ensureBase(UUID batch) {
        require(db.queryForObject("select exists(select from coverage_generation where batch_id=? and state='OPEN')",
            Boolean.class,batch));
        if (!version("public").equals(db.queryForObject(
                "select base_version from coverage_generation where batch_id=?",String.class,batch)))
            throw new IllegalStateException("BASE_CHANGED");
    }

    Work open(UUID batch) throws SQLException {
        ensureBase(batch);
        var connection=db.getDataSource().getConnection();
        try {
            connection.setSchema(stage(batch));
            var ds=new SingleConnectionDataSource(connection,true);
            return new Work(connection,new JdbcTemplate(ds),new DataSourceTransactionManager(ds));
        } catch(SQLException|RuntimeException e) { connection.close(); throw e; }
    }

    void record(UUID run,UUID batch,JsonNode report) {
        boolean passed=report.path("passed").asBoolean(false);
        if (passed) {
            require(batch.toString().equals(report.path("batchId").asString("")));
            gate.validate(report,run,Instant.now());
        }
        db.update("insert into coverage_run(run_id,batch_id,report,stage_version) values(?,?,?::jsonb,?)",
            run,batch,report.toString(),passed?version(stage(batch)):null);
    }

    private void install(String schema) {
        // Child tables first on removal. Never delete an ID referenced by a favorite.
        for(String name:TABLES.reversed()) if(!RETAIN.contains(name)) db.update("delete from "+name);
        db.update("update season set is_current=false where is_current");
        db.update("update participation set active=false");
        for(String name:TABLES) {
            String sql="insert into "+name+" overriding system value select * from "+schema+"."+name;
            if (RETAIN.contains(name)) {
                var columns=db.queryForList("""
                    select column_name from information_schema.columns where table_schema='public'
                    and table_name=? and column_name not in ('id') order by ordinal_position
                    """,String.class,name);
                String assignments=String.join(",",columns.stream().map(c->c+"=excluded."+c).toList());
                sql+=" on conflict(id) do update set "+assignments;
                if (name.equals("participation")) sql=sql.substring(0,sql.indexOf(" on conflict"))+
                    " on conflict(season_id,team_id) do update set active=excluded.active";
            }
            if (name.equals("fixture_kickoff_history")) sql+=" on conflict do nothing";
            db.update(sql);
            if (name.equals("fixture")) {
                db.update("update fixture f set detail_revision=s.detail_revision from "+schema+".fixture s where f.id=s.id");
            }
            if (SEQUENCES.contains(name)) advance("public",name);
        }
        db.execute("set constraints all immediate");
    }

    private void checkIds(String schema,UUID batch,JsonNode report) {
        var expected=new HashSet<String>();
        for(var row:report.path("rows")) expected.add(row.path("leagueId").asLong()+"/"+row.path("season").asInt());
        var pairs=db.queryForList("""
            select l.external_id||'/'||s.start_year from %1$s.season s
            join %1$s.league_source l on l.internal_id=s.league_id and l.provider='highlightly'
            join %1$s.publication c on c.import_id=s.schedule_import and c.scope='catalog' and c.provider=l.provider
            join %1$s.publication f on f.scope='fixtures:'||s.id and f.provider=l.provider
            join %1$s.import_run r on r.id=f.import_id and r.status='SUCCEEDED'
            join %1$s.import_run i on i.id=c.import_id and i.status='SUCCEEDED'
            where r.batch_id=? and i.batch_id=r.batch_id
            """.formatted(schema),String.class,batch);
        require(pairs.size()==10 && expected.equals(new HashSet<>(pairs)));
        // Both workspaces are private to this transaction, with the same normalized read contract.
        db.execute("set local search_path to "+schema);
        var snapshot=new HighlightlySnapshot(db,batch,json);
        for(var row:report.path("rows")) snapshot.verify(row);
        db.execute("set local search_path to public");
        for(String table:List.of("team","fixture")) {
            require(!db.queryForObject("select exists(select from favorite_"+table+" a left join "+schema+"."+table+
                " s on s.id=a."+table+"_id where s.id is null)",Boolean.class));
        }
        require(!db.queryForObject("select exists(select from "+schema+".import_run where status='RUNNING')",Boolean.class));
    }

    public UUID activate(UUID run) {
        var saved=db.queryForMap("select batch_id,report::text payload from coverage_run where run_id=? and not consumed",run);
        UUID batch=(UUID)saved.get("batch_id");
        var report=json.readTree((String)saved.get("payload"));
        gate.validate(report,run,Instant.now());
        require(batch.toString().equals(report.path("batchId").asString("")));
        String schema=stage(batch);
        tx.executeWithoutResult(status->{
            require(db.update("update coverage_run set consumed=true where run_id=? and not consumed",run)==1);
            require(db.update("""
                insert into provider_batch(batch_id,provider,status,previous_batch_id,coverage_run_id)
                values(?,'highlightly','PREPARING',(select batch_id from provider_batch where status='ACTIVE'),?)
                on conflict(batch_id) do update set coverage_run_id=excluded.coverage_run_id,status='PREPARING'
                where provider_batch.status='FAILED'
                """,batch,run)==1);
        });
        try {
            tx.executeWithoutResult(status->{
                lock();
                db.execute("lock table "+String.join(",",TABLES.stream().map(t->schema+"."+t).toList())+" in share mode");
                var versions=db.queryForMap("""
                    select g.base_version,r.stage_version from coverage_generation g join coverage_run r using(batch_id)
                    join provider_batch b using(batch_id) where g.state='OPEN' and r.run_id=? and b.status='PREPARING'
                    and b.coverage_run_id=r.run_id and b.previous_batch_id is not distinct from
                        (select batch_id from provider_batch where status='ACTIVE') for update
                    """,run);
                require(version("public").equals(versions.get("base_version")) && version(schema).equals(versions.get("stage_version")));
                checkIds(schema,batch,report);
                db.update("update provider_batch set status='VERIFIED' where batch_id=?",batch);
                copy(backup(batch),false);
                install(schema);
                checkIds("public",batch,report);
                gate.validate(report,run,Instant.now());
                db.update("update provider_batch set status='SUPERSEDED' where status='ACTIVE'");
                require(db.update("update provider_batch set status='ACTIVE',activated_at=clock_timestamp() where batch_id=? and status='VERIFIED'",batch)==1);
                db.update("update coverage_generation set state='ACTIVE' where batch_id=?",batch);
            });
        } catch(RuntimeException e) {
            db.update("update provider_batch set status='FAILED' where batch_id=? and status='PREPARING'",batch);
            throw e;
        }
        return batch;
    }

    public void rollback(UUID batch) {
        tx.executeWithoutResult(status->{
            lock();
            UUID previous=db.queryForObject("""
                select previous_batch_id from provider_batch where batch_id=? and status='ACTIVE' and provider='highlightly' for update
                """,UUID.class,batch);
            // Keep the original verification for native IDs retained for favorites.
            // Aliases on legacy entities must instead return to their pre-switch state.
            for(String entity:List.of("league","team","player","fixture")) {
                String table=entity+"_source";
                db.update("insert into "+backup(batch)+"."+table+
                    " select a.* from "+table+" a join "+entity+" e on e.id=a.internal_id"+
                    " where e.provider='highlightly' and a.provider=e.provider and e.external_id=a.external_id"+
                    " and not exists(select from "+backup(batch)+"."+entity+" old where old.id=e.id)");
            }
            install(backup(batch));
            db.update("update provider_batch set status='ROLLED_BACK' where batch_id=?",batch);
            if (previous!=null) require(db.update("update provider_batch set status='ACTIVE' where batch_id=? and status='SUPERSEDED'",previous)==1);
            db.update("update coverage_generation set state='ROLLED_BACK' where batch_id=?",batch);
        });
    }
}
