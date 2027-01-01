package vn.football.ingestion;

import java.util.*;
import org.springframework.boot.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.slf4j.LoggerFactory;
import vn.football.catalog.CatalogImporter;
import vn.football.matches.*;
import vn.football.standings.StandingsImporter;

@Component
@Profile("free & !production & !prod & !probe & !demo & !real & !coverage")
record ArchiveImport(JdbcTemplate db, CatalogImporter catalog, FixtureImporter fixtures,
                     StandingsImporter tables, MatchDetailImporter details) implements ApplicationRunner {
    @Override public void run(ApplicationArguments args) {
        if (!"free_archive".equals(db.queryForObject("select current_schema()",String.class)))
            throw new IllegalStateException("FREE_SCHEMA_REQUIRED");
        attempt("catalog",catalog::refresh); // Catalog publication remains atomic.
        for(boolean latest:List.of(true,false)) {
            attempt("fixtures",()->fixtures.refresh(latest));
            attempt("standings",()->tables.refresh(latest));
        }
        attempt("details",details::refresh);
    }

    private void attempt(String scope,Runnable action) {
        try { action.run(); }
        catch(RuntimeException ex) {
            var reason=String.valueOf(ex.getMessage());
            LoggerFactory.getLogger(ArchiveImport.class).warn("Archive {} incomplete: {}",scope,
                reason.matches("[A-Z_]+")?reason:ex.getClass().getSimpleName());
        }
    }
}
