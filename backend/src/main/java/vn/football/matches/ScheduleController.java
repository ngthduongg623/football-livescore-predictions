package vn.football.matches;

import java.time.*;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import vn.football.api.ApiExceptionHandler.Failure;
import vn.football.api.ApiResponse;

@RestController
public class ScheduleController {
    private final ScheduleRepository repository;

    public ScheduleController(ScheduleRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/api/v1/matches")
    ApiResponse<List<ScheduleRepository.Match>> schedule(@RequestParam String date, @RequestParam String tz,
            @RequestParam(required=false) String leagueId,
            @RequestParam(required=false) Long fromTime,@RequestParam(required=false) Long toTime) {
        if (!ZoneId.getAvailableZoneIds().contains(tz) || !date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")
                || leagueId != null && !leagueId.matches("[1-9][0-9]*")) throw new Failure(400);
        try {
            if(fromTime!=null||toTime!=null){
                if(fromTime==null||toTime==null||fromTime<0||toTime<=fromTime||toTime>253402300799999L)throw new Failure(400);
                return repository.results(Instant.ofEpochMilli(fromTime),Instant.ofEpochMilli(toTime),
                    leagueId==null?null:Long.valueOf(leagueId));
            }
            return repository.read(LocalDate.parse(date), ZoneId.of(tz), leagueId == null ? null : Long.valueOf(leagueId));
        } catch (DateTimeException | NumberFormatException e) {
            throw new Failure(400);
        }
    }
}
