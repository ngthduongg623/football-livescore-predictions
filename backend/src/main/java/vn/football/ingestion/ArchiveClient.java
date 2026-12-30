package vn.football.ingestion;

import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
@Primary
@Profile("free & !probe & !demo & !real")
class ArchiveClient extends FootballClient {
    private final JsonMapper json;
    private final Path dir;
    private final Set<Long> details=new HashSet<>();

    ArchiveClient(JsonMapper json,@Value("${football.archive-dir:/archive}") String directory) {
        super(RestClient.create(),"",100);
        this.json=json;
        dir=Path.of(directory);
        try(var files=Files.list(dir)) {
            files.map(p->p.getFileName().toString()).filter(n->n.matches("events-[0-9]+[.]json"))
                .filter(n->Files.isRegularFile(dir.resolve(n.replace("events-","statistics-"))))
                .forEach(n->details.add(Long.parseLong(n.substring(7,n.length()-5))));
        } catch(java.io.IOException e) { throw new IllegalStateException("ARCHIVE_UNREADABLE",e); }
    }

    @Override public boolean archive(){return true;}
    @Override public boolean hasDetails(long fixture){return details.contains(fixture);}
    @Override public JsonNode get(String path,Map<String,?> params) {
        if (path.equals("status")) return json.createObjectNode();
        String name=switch(path) {
            case "leagues" -> "leagues-"+params.get("id");
            case "fixtures/events","fixtures/statistics" -> path.substring(9)+"-"+params.get("fixture");
            case "teams","fixtures","standings","players" -> path+"-"+params.get("league")+"-"+params.get("season")
                +(path.equals("players")?"-"+params.get("page"):"");
            default -> throw new IllegalArgumentException("UNKNOWN_RESOURCE");
        };
        Path file=dir.resolve(name+".json");
        if(!Files.isRegularFile(file)) {
            if (path.equals("players") && Files.exists(dir.resolve("access.json"))) {
                for (var row:json.readTree(dir.resolve("access.json").toFile()).path("report")) {
                    if (name.equals("players-"+row.path("league")+"-"+row.path("season")+"-"+row.path("playerPages"))
                            && "PLAN_RESTRICTION".equals(row.path("lastPage").asString("")))
                        throw new IllegalStateException("PLAN_RESTRICTION");
                }
            }
            throw new IllegalStateException("NOT_DOWNLOADED");
        }
        return json.readTree(file.toFile());
    }
}
