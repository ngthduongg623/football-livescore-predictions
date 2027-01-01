package vn.football.ingestion;

import java.time.Instant;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in source inventory only. A stored result cannot prove a state transition. */
@EnabledIfSystemProperty(named="highlightly.notifications",matches="true")
class HighlightlyNotificationProbeIT {
    @Test void sample() {
        var json=new JsonMapper();
        try(var pg=new PostgreSQLContainer("postgres:19.0")){
            pg.start();
            var ds=new DriverManagerDataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());
            Flyway.configure().dataSource(ds).load().migrate();
            // At most ten requests including retries, plus the five-request reserve.
            var budget=new RequestBudget(new JdbcTemplate(ds),new DataSourceTransactionManager(ds),15);
            var api=new HighlightlyClient(System.getenv().getOrDefault("HIGHLIGHTLY_API_KEY",""),budget,json);
            int checked=0;
            var rows=json.createArrayNode();
            String dates=System.getProperty("highlightly.dates","");
            if(dates.isEmpty()){
                var report=json.readTree(new java.io.File(System.getProperty("highlightly.report","target/reports/discovery-dec31/probe-report.json")));
                assertEquals("highlightly",report.path("provider").asString());
                for(var row:report.path("rows"))rows.add(row);
            }else for(String date:dates.split(",")){
                if(!api.optionalAvailable())break;
                for(var game:api.all("matches",Map.of("leagueId",33973,"season",2025,"date",java.time.LocalDate.parse(date).toString()))){
                    rows.addObject().put("leagueId",33973).put("season",2025)
                        .putArray("attempts").addObject().put("matchId",game.path("id").asLong());
                }
                if(budget.snapshot().providerBound()==null)break;
            }
            for(var row:rows){
                if(!api.optionalAvailable())break;
                long id=row.at("/attempts/0/matchId").asLong(0);
                if(id<=0)continue;
                var response=api.get("matches/"+id,Map.of());
                assertTrue(response.isArray() && response.size()==1);
                var match=response.get(0);
                assertEquals(id,match.path("id").asLong());
                assertEquals(row.path("leagueId").asLong(),match.at("/league/id").asLong());
                assertEquals(row.path("season").asLong(),match.at("/league/season").asLong());
                var types=new TreeMap<String,Integer>();
                for(var event:match.path("events")){
                    var type=event.path("type").asString("");
                    if(Set.of("VAR Penalty","VAR Penalty Cancelled").contains(type))
                        System.out.printf("SC007 match=%d type=%s minute=%d team=%d id=%d%n",id,type,
                            event.path("time").asInt(-1),event.at("/team/id").asLong(-1),event.path("id").asLong(-1));
                    types.merge(type.matches("[A-Za-z -]{1,60}")?type:"unknown",1,Integer::sum);
                }
                System.out.printf("SC007 %s match=%d events=%s remaining=%s%n",Instant.now(),id,types,budget.snapshot().providerBound());
                checked++;
                if(budget.snapshot().providerBound()==null)break;
            }
            assertTrue(checked>0);
        }
    }
}
