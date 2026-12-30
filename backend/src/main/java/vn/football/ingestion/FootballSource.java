package vn.football.ingestion;

import java.time.*;
import java.util.List;

/** IDs are scoped to the provider. Missing measurements are null, never inferred. */
public interface FootballSource {
    String ARCHIVE = "api-football";
    String HIGHLIGHTLY = "highlightly";

    record Season(long leagueId, int startYear) {}
    record Team(long id, String name) {}
    record Score(int home, int away) {}
    enum Status { SCHEDULED, POSTPONED, CANCELLED, FIRST_HALF, HALF_TIME, SECOND_HALF,
                  EXTRA_TIME, PENALTIES, SUSPENDED, FINISHED }
    record Fixture(long id, Season season, String stage, String round, Team home, Team away,
                   Instant kickoff, LocalDate scheduledDate, ZoneId zone, Status status,
                   Score score, Score penalties, Instant finishedAt) {}
    record Event(String key, String period, int minute, int addedMinute, int ordinal,
                 String kind, long teamId, Long playerId, Long relatedPlayerId, boolean revoked) {}
    record Stats(long teamId, Integer possessionPct, Integer shots, Integer onTarget,
                 Integer corners, Integer yellow, Integer red) {}
    record Detail(Fixture fixture, List<Event> events, List<Stats> statistics) {}
    record Standing(Team team, int position, int played, int wins, int draws, int losses,
                    Integer scored, Integer conceded, int points) {}
    record Table(Season season, String stage, String group, Instant publishedAt, List<Standing> rows) {}
    record Player(long id, String name, String position, Season season, long teamId,
                  Integer appearances, Integer goals, Integer assists) {}

    String provider();
    List<Fixture> schedule(Season season);
    List<Table> standings(Season season);
    Detail detail(long fixtureId);
    List<Player> profiles(Season season, long teamId);
}
