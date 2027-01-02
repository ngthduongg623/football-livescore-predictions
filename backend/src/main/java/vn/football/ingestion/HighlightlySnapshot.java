package vn.football.ingestion;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static vn.football.ingestion.CoverageGate.require;

/** Read back the normalized output of the shared importers, scoped to one batch.
 * Construct a new reader for each check, inside the staging or installation transaction.
 * IDs exposed by FootballSource are provider IDs, never the original owner columns. */
final class HighlightlySnapshot implements FootballSource {
    private final JdbcTemplate db;
    private final UUID batch;
    private final JsonMapper json;
    private final Map<Long,Fixture> fixtures=new HashMap<>();
    private final Map<Long,Long> internal=new HashMap<>();
    private final Map<Season,Long> seasons=new HashMap<>();
    private final Map<Long,Long> snapshots=new HashMap<>();

    HighlightlySnapshot(JdbcTemplate db,UUID batch,JsonMapper json) {
        this.db=db;
        this.batch=batch;
        this.json=json;
    }

    @Override
    public String provider() { return HIGHLIGHTLY; }

    private long publication(String scope) {
        return db.queryForObject("""
            select r.id from publication p join import_run r on r.id=p.import_id
            where p.provider='highlightly' and r.provider=p.provider and r.scope=p.scope
            and r.status='SUCCEEDED' and r.batch_id=? and p.scope=?
            """,Long.class,batch,scope);
    }

    private long seasonId(Season season) {
        return seasons.computeIfAbsent(season,key->db.queryForObject("""
            select s.id from season s join league_source l on l.internal_id=s.league_id
            where l.provider='highlightly' and l.external_id=? and s.start_year=? and s.schedule_import=?
            """,Long.class,key.leagueId(),key.startYear(),publication("catalog")));
    }

    private static Instant time(java.sql.Timestamp timestamp) {
        return timestamp==null?null:timestamp.toInstant();
    }

    @Override
    public List<Fixture> schedule(Season season) {
        long id=seasonId(season);
        return db.query("""
            select f.*,g.name stage_name,x.external_id match_id,h.external_id home_ext,a.external_id away_ext,
                ht.name home_name,at.name away_name from fixture f join stage g on g.id=f.stage_id and g.season_id=f.season_id
            join fixture_source x on x.internal_id=f.id and x.provider='highlightly'
            join team_source h on h.internal_id=f.home_id and h.provider=x.provider
            join team_source a on a.internal_id=f.away_id and a.provider=x.provider
            join team ht on ht.id=f.home_id join team at on at.id=f.away_id
            where f.season_id=? and f.schedule_import=?
            """,(rs,n)->{
                long external=rs.getLong("match_id");
                var f=new Fixture(external,season,rs.getString("stage_name"),rs.getString("round"),
                    new Team(rs.getLong("home_ext"),rs.getString("home_name")),
                    new Team(rs.getLong("away_ext"),rs.getString("away_name")),
                    time(rs.getTimestamp("kickoff_at")),rs.getObject("scheduled_date",LocalDate.class),
                    ZoneId.of(rs.getString("schedule_zone")),Status.valueOf(rs.getString("status")),
                    rs.getObject("home_goals")==null?null:new Score(rs.getInt("home_goals"),rs.getInt("away_goals")),
                    rs.getObject("home_pen")==null?null:new Score(rs.getInt("home_pen"),rs.getInt("away_pen")),
                    time(rs.getTimestamp("finished_at")));
                fixtures.put(external,f);
                internal.put(external,rs.getLong("id"));
                return f;
            },id,publication("fixtures:"+id));
    }

    @Override
    public Detail detail(long fixtureId) {
        if(!internal.containsKey(fixtureId)) {
            var season=db.queryForObject("""
                select l.external_id,s.start_year from fixture_source x join fixture f on f.id=x.internal_id
                join season s on s.id=f.season_id join league_source l on l.internal_id=s.league_id
                where x.provider='highlightly' and x.external_id=? and l.provider=x.provider
                """,(rs,n)->new Season(rs.getLong(1),rs.getInt(2)),fixtureId);
            schedule(season);
        }
        require(internal.containsKey(fixtureId));
        long id=internal.get(fixtureId);
        publication("details:"+id);
        var events=db.query("""
            select e.*,t.external_id team,p.external_id player,r.external_id related from match_event e
            join team_source t on t.internal_id=e.team_id and t.provider='highlightly'
            left join player_source p on p.internal_id=e.player_id and p.provider=t.provider
            left join player_source r on r.internal_id=e.related_player_id and r.provider=t.provider where fixture_id=?
            order by ordinal
            """,(rs,n)->new Event(rs.getString("event_key"),rs.getString("period"),rs.getInt("minute"),
                rs.getInt("added_minute"),rs.getInt("ordinal"),rs.getString("kind"),rs.getLong("team"),
                rs.getObject("player",Long.class),rs.getObject("related",Long.class),rs.getBoolean("revoked")),id);
        var stats=db.query("""
            select m.*,t.external_id from match_stats m join team_source t on t.internal_id=m.team_id
            where t.provider='highlightly' and fixture_id=?
            """,(rs,n)->new Stats(rs.getLong("external_id"),rs.getObject("possession_pct",Integer.class),
                rs.getObject("shots",Integer.class),rs.getObject("shots_on_target",Integer.class),
                rs.getObject("corners",Integer.class),rs.getObject("yellow_cards",Integer.class),
                rs.getObject("red_cards",Integer.class)),id);
        return new Detail(fixtures.get(fixtureId),events,stats);
    }

    @Override
    public List<Table> standings(Season season) {
        var result=new ArrayList<Table>();
        for(var group:db.queryForList("select id,name,group_code from stage where has_table and season_id=?",seasonId(season))) {
            long stage=(Long)group.get("id");
            publication("standings:"+stage);
            // Identical re-publications can reuse the most recent snapshot of this batch.
            var snapshot=db.queryForMap("""
                select b.id,b.published_at from table_snapshot b join import_run r on r.id=b.import_id
                where b.stage_id=? and r.batch_id=? and r.status='SUCCEEDED' and r.provider='highlightly'
                and r.scope='standings:'||b.stage_id order by b.published_at desc,b.id desc limit 1
                """,stage,batch);
            var rows=db.query("""
                select r.*,t.name,a.external_id from table_row r join team t on t.id=r.team_id
                join team_source a on a.internal_id=t.id and a.provider='highlightly'
                where r.snapshot_id=? order by rank
                """,(rs,n)->new Standing(new Team(rs.getLong("external_id"),rs.getString("name")),
                    rs.getInt("rank"),rs.getInt("played"),rs.getInt("won"),rs.getInt("drawn"),rs.getInt("lost"),
                    rs.getObject("goals_for",Integer.class),rs.getObject("goals_against",Integer.class),rs.getInt("points")),
                    snapshot.get("id"));
            snapshots.put((Long)snapshot.get("id"),stage);
            result.add(new Table(season,(String)group.get("name"),(String)group.get("group_code"),
                time((java.sql.Timestamp)snapshot.get("published_at")),rows));
        }
        return result;
    }

    @Override
    public List<Player> profiles(Season season,long teamId) {
        publication("players:"+seasonId(season));
        return db.query("""
            select a.external_id,p.name,b.position,b.appearances,b.goals,b.assists from player_season_team b
            join player p on p.id=b.player_id join player_source a on a.internal_id=p.id and a.provider='highlightly'
            join team_source t on t.internal_id=b.team_id and t.provider=a.provider
            where b.season_id=? and t.external_id=?
            """,(rs,n)->new Player(rs.getLong("external_id"),rs.getString("name"),rs.getString("position"),
                season,teamId,rs.getObject("appearances",Integer.class),rs.getObject("goals",Integer.class),
                rs.getObject("assists",Integer.class)),seasonId(season),teamId);
    }

    void verify(JsonNode row) {
        var season=new Season(row.path("leagueId").asLong(),row.path("season").asInt());
        var games=schedule(season);
        require(db.queryForObject("""
            select is_current from season where id=?
            """,Boolean.class,seasonId(season))=="current".equals(row.path("period").asString()));
        var evidence=row.at("/checks/schedule/evidence");
        var sample=fixtures.get(evidence.path("match_id").asLong());
        require(sample!=null && sample.season().equals(season) && sample.status()==Status.FINISHED
            && internal.get(sample.id())==evidence.path("id").asLong()
            && sample.home().id()==evidence.path("home_id").asLong() && sample.away().id()==evidence.path("away_id").asLong()
            && sample.kickoff().equals(Instant.parse(evidence.path("kickoff_at").asString()))
            && sample.score().equals(new Score(evidence.path("home_goals").asInt(),evidence.path("away_goals").asInt())));
        var shots=row.at("/checks/details/evidence");
        long match=shots.path("matchId").asLong();
        require(internal.containsKey(match) && internal.get(match)==shots.path("id").asLong());
        var detail=detail(match);
        require(detail.fixture().season().equals(season) && detail.fixture().status()==Status.FINISHED
            && !detail.events().isEmpty() && detail.statistics().size()==2);
        for(String side:List.of("home","away")) {
            var team=side.equals("home")?detail.fixture().home():detail.fixture().away();
            require(detail.statistics().stream().anyMatch(s->s.teamId()==team.id()
                && Objects.equals(s.shots(),shots.hasNonNull(side+"_shots")?shots.path(side+"_shots").asInt():null)
                && Objects.equals(s.onTarget(),shots.path(side+"_target").asInt())));
        }
        var all=new HashSet<Long>();
        var regular=new HashSet<Long>();
        for(var f:games) {
            all.add(f.home().id());
            all.add(f.away().id());
            if ("Regular Season".equals(f.stage())) {
                regular.add(f.home().id());
                regular.add(f.away().id());
            }
        }
        var table=row.at("/checks/standings/evidence");
        snapshots.clear();
        var ranked=new HashSet<Long>();
        for(var group:standings(season)) for(var standing:group.rows())
            require(ranked.add(standing.team().id()));
        require(snapshots.containsKey(table.path("id").asLong()) && ranked.equals(regular)
            && ranked.size()==table.path("teams").asInt());
        var roster=row.at("/checks/roster/evidence");
        var player=row.at("/checks/player/evidence");

        long run=publication("players:"+seasonId(season));
        var proof=json.readTree(db.queryForObject("select registration::text from roster_evidence where import_id=?",String.class,run));
        require(proof.path("leagueId").asLong()==season.leagueId() && proof.path("year").asInt()==season.startYear());
        boolean partial="MATCH".equals(roster.path("mode").asString(""));
        require(partial=="MATCH".equals(proof.path("mode").asString(""))
            && partial==db.queryForObject("select squad_partial from import_run where id=?",Boolean.class,run));
        if (partial) {
            require(proof.path("matchId").asLong()==sample.id() && roster.path("matchId").asLong()==sample.id());
            all.retainAll(Set.of(sample.home().id(),sample.away().id()));
        }
        require(all.equals(CoverageGate.teamIds(roster.path("requiredTeamIds"))));
        boolean matched=false;
        int count=0;
        for(var team:proof.path("teams")) {
            long teamId=team.path("teamId").asLong();
            require(all.remove(teamId));
            var members=new HashSet<Long>();
            if (partial) members.addAll(CoverageGate.teamIds(team.path("playerIds")));
            else for(var notice:team.path("notices")) for(var member:notice.path("players"))
                require(members.add(HighlightlyImport.id(member.path("id"))));
            if (partial && proof.has("clubEvidence") && teamId==player.path("team_id").asLong()) {
                var evidenceClub=proof.path("clubEvidence");
                var starters=CoverageGate.teamIds(evidenceClub.path("starters"));
                var lineup=CoverageGate.teamIds(team.path("starterIds"));
                require(evidenceClub.path("teamId").asLong()==teamId && starters.size()==2
                    && starters.contains(player.path("player_id").asLong()) && members.containsAll(lineup)
                    && lineup.containsAll(starters)
                    && !evidenceClub.path("club").asString("").isBlank());
            }
            var profiles=profiles(season,teamId);
            require(!profiles.isEmpty());
            for(var p:profiles) {
                require(members.remove(p.id()));
                count++;
                if(p.id()==player.path("player_id").asLong() && teamId==player.path("team_id").asLong())
                    matched=Objects.equals(p.appearances(),player.path("appearances").asInt())
                        && Objects.equals(p.goals(),player.path("goals").asInt());
            }
            require(members.isEmpty());
        }
        require(matched && all.isEmpty() && count==roster.path("registrations").asInt());
    }
}
