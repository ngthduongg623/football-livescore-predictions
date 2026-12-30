package vn.football.ingestion;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.football.catalog.CatalogImporter;
import vn.football.catalog.Competition;
import vn.football.matches.FixtureImporter;

@Service
@Profile("real & !demo & !free & !probe & !coverage")
public record HighlightlySchedule(JdbcTemplate db, ImportPublisher publisher, ProviderIdentity ids,
                                  HighlightlyClient api, JsonMapper json) {
    private record Snapshot(Competition.Verified scope, List<FootballSource.Fixture> fixtures) {}

    public void refresh(Instant sourceUpdated) throws IOException {
        try (var input = new ClassPathResource("highlightly/seasons.json").getInputStream()) {
            refresh(json.readTree(input),sourceUpdated);
        }
    }

    private UUID active(boolean lock) {
        return db.queryForList("""
            select batch_id from provider_batch where (status='ACTIVE' or (status='PREPARING' and starts_with(current_schema(),'hly_stage_')))
            and provider='highlightly'
            """ + (lock ? " for share" : ""),UUID.class).stream().findFirst()
            .orElseThrow(() -> new IllegalStateException("NO_ACTIVE_BATCH"));
    }

    private long begin(String scope, UUID batch) {
        long run = publisher.begin(scope);
        db.update("update import_run set batch_id=? where id=?",batch,run);
        return run;
    }

    public void refresh(JsonNode config, Instant sourceUpdated) {
        UUID batch = active(false);
        long catalog = begin("catalog",batch);
        try {
            if (!config.isArray() || config.isEmpty()) throw new IllegalStateException("EMPTY_CONFIG");
            var leagues = new HashSet<Integer>();
            var matches = new HashSet<Long>();
            var snapshots = new ArrayList<Snapshot>();
            for (var league : config) {
                if (!leagues.add(league.path("leagueId").asInt())) throw new IllegalStateException("DUPLICATE_LEAGUE");
                var source = api.all("leagues",Map.of("countryName",league.path("country").asString()));
                for (var scope : Competition.verify(league,source)) {
                    var rows = api.all("matches",Map.of("leagueId",scope.league().id(),"season",scope.season().year()));
                    if (rows.isEmpty()) throw new IllegalStateException("MISSING_SCHEDULE");
                    var games = rows.stream().map(row -> FixtureImporter.normalize(row,scope)).toList();
                    for (var game : games)
                        if (!matches.add(game.id())) throw new IllegalStateException("DUPLICATE_FIXTURE");
                    snapshots.add(new Snapshot(scope,games));
                    publisher.stage(catalog,snapshots.size(),config.size()*2,json.writeValueAsString(snapshots.getLast()));
                }
            }
            // Nested publications join this transaction. A failed season rolls back the entire catalog.
            publisher.publishChecked(catalog,sourceUpdated,(pages,duplicate) -> {
                if (!batch.equals(active(true))) throw new IllegalStateException("BATCH_CHANGED");
                var previous = db.queryForList("""
                    select ls.external_id from league_source ls join season s on s.league_id=ls.internal_id
                    join publication p on p.import_id=s.schedule_import join import_run i on i.id=p.import_id
                    where ls.provider='highlightly' and p.scope='catalog' and i.batch_id=? and s.is_current
                    """,Integer.class,batch);
                if (!leagues.containsAll(previous)) throw new IllegalStateException("INCOMPLETE_CATALOG");
                for (var snapshot : snapshots) {
                    var scope = CatalogImporter.saveHighlightly(db,ids,catalog,snapshot.scope(),snapshot.fixtures());
                    long run = begin("fixtures:"+scope.season(),batch);
                    publisher.stage(run,1,1,json.writeValueAsString(snapshot.fixtures()));
                    publisher.publishChecked(run,sourceUpdated,(data,same) -> {
                        if (!publisher.activeTeamIds(scope.season()).equals(scope.teams().keySet()))
                            throw new IllegalStateException("INACTIVE_TEAM");
                        for (var game : snapshot.fixtures())
                            FixtureImporter.saveHighlightly(db,ids,scope,run,game);
                    });
                }
            });
        } catch (RuntimeException failure) {
            publisher.fail(catalog,failure);
            throw failure;
        }
    }
    /** Daily refresh keeps the verified catalog generation and does not fetch the previous season. */
    public void refreshSeason(HighlightlyImport input,long seasonId,Instant now) {
        var season=input.season(seasonId,false);
        var verified=db.queryForObject("""
            select l.name,l.country,s.starts_on,s.ends_on,s.is_current,s.coverage::text,
                   e.zone,e.source_url,e.verified_at,e.confirmed_ranges::text
            from season s join league l on l.id=s.league_id join season_evidence e
                on e.league_id=l.id and e.start_year=s.start_year where s.id=?
            """,(rs,n)->new Competition.Verified(
                new Competition(Math.toIntExact(season.league()),rs.getString(1),rs.getString(2)),
                new Competition.Season(season.year(),rs.getDate(3).toLocalDate(),rs.getDate(4).toLocalDate(),
                    rs.getBoolean(5),json.readTree(rs.getString(6))),java.time.ZoneId.of(rs.getString(7)),
                rs.getString(8),rs.getTimestamp(9).toInstant(),rs.getString(10)),seasonId);
        EvidenceTime.check(verified.verifiedAt(),java.time.Duration.ofDays(30));
        long run=begin("fixtures:"+seasonId,season.batch());
        try {
            var games=api.all("matches",Map.of("leagueId",season.league(),"season",season.year())).stream()
                .map(row->FixtureImporter.normalize(row,verified)).toList();
            if(games.isEmpty()) throw new IllegalStateException("MISSING_SCHEDULE");
            publisher.stage(run,1,1,json.writeValueAsString(games));
            publisher.publishChecked(run,now,()->input.check(season),(pages,same)->{
                var scope=CatalogImporter.saveHighlightly(db,ids,season.catalog(),verified,games);
                if(scope.season()!=seasonId || !publisher.activeTeamIds(seasonId).equals(scope.teams().keySet()))
                    throw new IllegalStateException("INACTIVE_TEAM");
                for(var game:games) FixtureImporter.saveHighlightly(db,ids,scope,run,game);
            });
        } catch(RuntimeException e) { publisher.fail(run,e); throw e; }
    }
}
