package vn.football.ingestion;

import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("demo")
public class DemoLoader implements ApplicationRunner {
    private final JdbcTemplate db;

    public DemoLoader(JdbcTemplate db) {
        this.db = db;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!"football_demo".equals(db.queryForObject("select current_database()", String.class))) {
            throw new IllegalStateException("Demo requires football_demo");
        }
        var scripts = new ResourceDatabasePopulator(new ClassPathResource("demo/catalog.sql"));
        for (var name : List.of("fixtures","details","standings","players")) {
            var file = new ClassPathResource("demo/" + name + ".sql");
            if (file.exists()) scripts.addScript(file);
        }
        scripts.execute(db.getDataSource());
    }
}
