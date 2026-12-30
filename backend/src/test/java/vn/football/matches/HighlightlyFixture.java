package vn.football.matches;

import java.time.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.env.MockEnvironment;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.football.ingestion.*;

@Testcontainers
public abstract class HighlightlyFixture {
    @Container static final PostgreSQLContainer pg=new PostgreSQLContainer("postgres:19.0");
    protected final JsonMapper json=new JsonMapper();
    protected final SchedulePages api=new SchedulePages();
    protected final Instant first=Instant.parse("2026-12-30T00:00:00Z");
    protected final ZoneId zone=ZoneId.of("Asia/Ho_Chi_Minh");
    protected final Map<String,List<JsonNode>> matches=new HashMap<>();
    protected final MockEnvironment env=new MockEnvironment();
    protected HighlightlySchedule importer;
    protected HighlightlyImport input;
    protected JdbcTemplate db;
    protected ScheduleRepository schedule;
    protected JsonNode config;

    protected JsonNode resource(String file) throws Exception {
        try(var input=new ClassPathResource(file).getInputStream()){ return json.readTree(input); }
    }

    protected Set<Integer> leagues() { return Set.of(33973,52695); }

    @BeforeEach protected void setup() throws Exception {
        var ds=new DriverManagerDataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());
        Flyway.configure().dataSource(ds).load().migrate();
        db=new JdbcTemplate(ds);
        new ResourceDatabasePopulator(new ClassPathResource("provider/highlightly/active-batch.sql")).execute(ds);
        env.setActiveProfiles("real");
        schedule=new ScheduleRepository(db,env);
        var publisher = new ImportPublisher(db,new DataSourceTransactionManager(ds),"highlightly");
        input = new HighlightlyImport(db,publisher,new ProviderIdentity(db),api,json);
        importer=new HighlightlySchedule(db,publisher,new ProviderIdentity(db),api,json);
        var configRows=json.createArrayNode();
        for(var c:resource("highlightly/seasons.json")) {
            if(!leagues().contains(c.path("leagueId").asInt())) continue;
            for(var period:c.path("years"))
                ((ObjectNode)period).put("verifiedAt",Instant.now().minusSeconds(1).toString());
            configRows.add(c);
            var country=c.path("country").asString();
            var league=json.createObjectNode();
            league.put("id",c.path("leagueId").asInt()).put("name",c.path("name").asString());
            league.putObject("country").put("name",country);
            league.putArray("seasons").addObject().put("season",2026);
            ((tools.jackson.databind.node.ArrayNode)league.path("seasons")).addObject().put("season",2025);
            api.add("leagues",Map.of("countryName",country),List.of(league));
        }
        config=configRows;
        ((ObjectNode)config.at("/0/years/0")).putArray("confirmedRanges").addObject()
            .put("from","2026-12-05T17:00:00Z").put("to","2026-12-07T17:00:00Z");
        for(var row:resource("provider/highlightly/matches.json")) {
            int id=row.at("/league/id").asInt(), year=row.at("/league/season").asInt();
            var list=new ArrayList<JsonNode>();
            list.add(row);
            matches.put(id+"/"+year,list);
            api.add("matches",Map.of("leagueId",id,"season",year),list);
        }
        var regular=matches.get("52695/2025").getFirst().deepCopy();
        ((ObjectNode)regular).put("id",909).put("round","Regular Season - 34");
        ((ObjectNode)regular.path("awayTeam")).put("id",9900).put("name","Other");
        matches.get("52695/2025").add(regular);
    }

    protected long id(String sql) { return db.queryForObject(sql,Long.class); }
}
