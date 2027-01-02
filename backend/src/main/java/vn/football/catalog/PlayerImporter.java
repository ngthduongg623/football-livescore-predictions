package vn.football.catalog;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.football.ingestion.*;

@Service
@org.springframework.context.annotation.Profile("free & !real & !demo & !probe")
public class PlayerImporter {
    private final JdbcTemplate db;
    private final FootballClient client;
    private final ImportPublisher publisher;
    private final JsonMapper json;

    public PlayerImporter(JdbcTemplate db, FootballClient client, ImportPublisher publisher, JsonMapper json) {
        this.db=db;
        this.client=client;
        this.publisher=publisher;
        this.json=json;
    }

    private record Season(long id, int league, int year) {}

    public void refresh(boolean current) {
        var seasons=db.query("""
            select s.id,l.external_id,s.start_year from league l
            join season c on c.league_id=l.id and c.is_current
            join season s on s.league_id=l.id and s.start_year=c.start_year-?
            where l.provider=?
            -- A partial quota stop keeps its place. Local data errors rotate to the back.
            order by (select max(r.id) from import_run r
                where r.provider=l.provider and r.scope='players:'||s.id
                  and r.error_code is distinct from 'QUOTA') nulls first,l.id
            """,(rs,n)->new Season(rs.getLong(1),rs.getInt(2),rs.getInt(3)),current?0:1,vn.football.ingestion.FootballSource.ARCHIVE);
        FootballClient.syncIndependent(client,seasons,this::refresh);
    }

    private void refresh(Season s) {
        long run=publisher.begin("players:"+s.id);
        try {
            client.forEachPage("players",Map.of("league",s.league,"season",s.year),body->{
                var rows=validatedPage(body);
                publisher.stage(run,body.at("/paging/current").asInt(),body.at("/paging/total").asInt(),rows.toString());
            });
            publisher.publishChecked(run,null,(pages,duplicate)->{
                var active=publisher.activeTeamIds(s.id);
                if (!duplicate) db.update("delete from player_season_team where season_id=?",s.id);
                for (var page:pages) for (var row:json.readTree(page)) {
                    for (var line:row.path("statistics")) {
                        if (inSeason(s,line) && !active.contains(line.at("/team/id").asLong()))
                            throw new IllegalStateException("INACTIVE_TEAM");
                    }
                    if (!duplicate) save(s,row);
                }
            });
        } catch (RuntimeException failure) {
            publisher.fail(run,failure);
            throw failure;
        }
    }

    public static JsonNode validatedPage(JsonNode body) {
        var rows=body.path("response");
        if (!rows.isArray() || rows.isEmpty()) throw new IllegalStateException("EMPTY_PLAYERS");
        if (body.has("results") && (!body.get("results").isIntegralNumber()
                || body.get("results").asLong()!=rows.size())) throw new IllegalStateException("SHORT_PAGE");
        for (var row:rows) {
            var name=row.at("/player/name");
            if (!name.isString() || name.asString().isBlank()) throw new IllegalStateException("MISSING_PLAYER_NAME");
        }
        return rows;
    }

    private static Integer stat(JsonNode line,String path) {
        var value=line.at(path);
        if (value.isMissingNode() || value.isNull()) return null;
        if (!value.isIntegralNumber() || !value.canConvertToInt()) throw new IllegalStateException("INVALID_STAT");
        return value.asInt();
    }

    private static boolean inSeason(Season s,JsonNode line) {
        return line.at("/league/id").asInt()==s.league && line.at("/league/season").asInt()==s.year;
    }

    private void save(Season s,JsonNode row) {
        var player=row.path("player");
        long id=db.queryForObject("""
            insert into player(provider,external_id,name) values(?,?,?)
            on conflict(provider,external_id) do update set name=excluded.name returning id
            """,Long.class,vn.football.ingestion.FootballSource.ARCHIVE,player.path("id").asLong(),player.path("name").asString());
        boolean found=false;
        for (var line:row.path("statistics")) {
            if (!inSeason(s,line)) continue;
            var position=line.at("/games/position");
            int count=db.update("""
                insert into player_season_team(player_id,season_id,team_id,position,appearances,goals,assists)
                select ?,?,id,?,?,?,? from team where provider=? and external_id=?
                """,id,s.id,position.isString()?position.asString():null,stat(line,"/games/appearences"),
                stat(line,"/goals/total"),stat(line,"/goals/assists"),vn.football.ingestion.FootballSource.ARCHIVE,line.at("/team/id").asLong());
            if (count!=1) throw new IllegalStateException("INVALID_TEAM");
            found=true;
        }
        if (!found) throw new IllegalStateException("MISSING_STATISTICS");
    }

    @Service("highlightlyPlayers")
    @org.springframework.context.annotation.Profile("real & !demo & !free & !probe & !coverage")
    public record Highlightly(HighlightlyImport input, HighlightlyRoster roster) {
        record Numbers(Integer appearances,Integer goals,Integer assists) {}
        private record Member(long external,String name,String position,Map<Long,Numbers> teams) {}

        public void refreshMatch(long season) {
            var scope=input.season(season,false);
            var sheets=new MatchRoster(input);
            var publisher=input.publisher();
            long run=input.begin("players:"+season,scope);
            try {
                var sample=sheets.fetch(scope);
                var members=new ArrayList<Member>();
                record Witness(int index,String label,Numbers numbers) {}
                var witnesses=new HashMap<Long,Witness>();
                boolean verified=false;
                int attempts=0;
                for (var item:sample.entries().entrySet()) {
                    long external=item.getKey(),team=item.getValue().team();
                    String name=item.getValue().name(),position=item.getValue().position();
                    var numbers=new Numbers(null,null,null);
                    if (!verified && attempts++<3) {
                        var profile=roster.profile(external);
                        name=profile.path("name").asString();
                        position=profile.path("position").asString(position);
                        var rows=input.one("players/"+external+"/statistics",external).path("perCompetition");
                        if (!rows.isArray()) throw new IllegalStateException("INVALID_STATISTICS");
                        var alias=sample.plan().teams().get(team).alias();
                        var selected=input.json().createArrayNode();
                        for (var row:rows) {
                            if (alias.label().equals(row.path("club").asString(""))
                                    && alias.league().equals(row.path("league").asString(""))
                                    && (!row.hasNonNull("teamId") || HighlightlyImport.id(row.path("teamId"))==team)
                                    && (!row.hasNonNull("leagueId") || HighlightlyImport.id(row.path("leagueId"))==scope.league()))
                                selected.add(row);
                        }
                        numbers=statistics(scope.year(),sample.plan(),external,selected).get(team);
                        if (numbers.appearances()==null && item.getValue().starter()) {
                            var candidate=uniqueAppearance(scope,team,alias,rows);
                            if (candidate!=null) {
                                var label=HighlightlyRoster.text(candidate,"club");
                                var stats=new Numbers(stat(candidate,"/gamesPlayed"),stat(candidate,"/goals"),stat(candidate,"/assists"));
                                var first=witnesses.putIfAbsent(team,new Witness(members.size(),label,stats));
                                if (first!=null && !first.label().equals(label))
                                    throw new IllegalStateException("AMBIGUOUS_CLUB");
                                if (first!=null && (first.numbers().goals()!=null || stats.goals()!=null)) {
                                    var previous=members.get(first.index());
                                    members.set(first.index(),new Member(previous.external(),previous.name(),previous.position(),
                                        Map.of(team,first.numbers())));
                                    sample.proof().putObject("clubEvidence").put("teamId",team).put("club",label)
                                        .putArray("starters").add(previous.external()).add(external);
                                    numbers=stats;
                                    verified=true;
                                }
                            }
                        }
                        verified=verified || (numbers.appearances()!=null && numbers.goals()!=null);
                    }
                    members.add(new Member(external,name,position,Map.of(team,numbers)));
                }
                if (!verified) throw new IllegalStateException("NO_VERIFIED_PROFILE");
                publisher.stage(run,1,1,input.json().writeValueAsString(Map.of("proof",sample.proof(),"members",members)));
                publisher.publishChecked(run,sample.plan().through(),()->input.check(scope),(pages,same)->{
                    sheets.check(season);
                    if (!sample.game().equals(sheets.latest(season))) throw new IllegalStateException("FIXTURE_CHANGED");
                    input.db().update("update import_run set squad_partial=true where id=?",run);
                    publish(season,run,sample.proof(),sample.plan(),members);
                });
            } catch (RuntimeException e) {
                publisher.fail(run,e);
                throw e;
            }
        }

        // A starter played for this team. Require two independently identified starters with
        // the same sole league club for this season. Do not infer a link from similar spelling.
        private JsonNode uniqueAppearance(HighlightlyImport.Season scope,long team,HighlightlyRoster.Club alias,JsonNode rows) {
            String season=String.format(Locale.ROOT,"%02d/%02d",scope.year()%100,(scope.year()+1)%100);
            JsonNode found=null;
            for (var row:rows) {
                if (!"national league".equals(row.path("type").asString(""))
                        || !season.equals(row.path("season").asString(""))
                        || !alias.league().equals(row.path("league").asString(""))) continue;
                if (found!=null || (row.hasNonNull("teamId") && HighlightlyImport.id(row.path("teamId"))!=team)
                        || (row.hasNonNull("leagueId") && HighlightlyImport.id(row.path("leagueId"))!=scope.league()))
                    return null;
                found=row;
            }
            return found!=null && found.path("gamesPlayed").isIntegralNumber() && found.path("gamesPlayed").asLong()>0
                ? found:null;
        }

        public java.time.Instant refresh(long season,JsonNode proof) {
            var scope=input.season(season,false);
            var publisher=input.publisher();
            String key="players:"+season;
            long run=input.begin(key,scope);
            Long work=null;
            try {
                var plan=roster.verify(scope,proof);
                prepare(scope,proof);
                int page=0;
                var members=new ArrayList<Member>();
                for (long external:plan.players()) {
                    work=external;
                    cursor(key,external,null);
                    var member=load(scope,plan,external);
                    members.add(member);
                    publisher.stage(run,++page,plan.players().size(),input.json().writeValueAsString(member));
                }
                var first=input.db().queryForObject("""
                    select min(fetched_at) from roster_checkpoint where season_id=?
                    """,java.sql.Timestamp.class,season).toInstant();
                publisher.publishChecked(run,plan.through(),()->input.check(scope),(pages,same)->{
                    roster.verify(scope,proof);
                    vn.football.ingestion.EvidenceTime.check(first,roster.ttl(scope));
                    if (!publisher.activeTeamIds(season).equals(plan.teams().keySet()))
                        throw new IllegalStateException("ROSTER_CHANGED");
                    publish(season,run,proof,plan,members);
                    input.db().update("delete from roster_work where season_id=?",season);
                    cursor(key,null,null);
                });
                return first;
            } catch (RuntimeException e) {
                publisher.fail(run,e);
                boolean quota="QUOTA".equals(e.getMessage());
                cursor(key,work,quota?"QUOTA":"INVALID_DATA");
                if (!quota && work!=null) input.db().update(
                    "delete from roster_checkpoint where season_id=? and external_id=?",season,work);
                throw e;
            }
        }

        private void cursor(String key,Long external,String error) {
            input.db().update("""
                insert into sync_cursor(provider,next_scope,work_id,data_at,error_code)
                values('highlightly',?,?,clock_timestamp(),?)
                on conflict(provider) do update set next_scope=excluded.next_scope,work_id=excluded.work_id,
                    data_at=excluded.data_at,error_code=excluded.error_code
                """,key,external==null?null:external.toString(),error);
        }

        private void prepare(HighlightlyImport.Season scope,JsonNode proof) {
            input.publisher().atomic(()->{
                input.check(scope);
                input.db().update("""
                    delete from roster_work where season_id=? and (catalog_id<>? or proof<>?::jsonb)
                    """,scope.id(),scope.catalog(),proof.toString());
                input.db().update("""
                    insert into roster_work(season_id,catalog_id,proof) values(?,?,?::jsonb) on conflict do nothing
                    """,scope.id(),scope.catalog(),proof.toString());
                input.db().update("""
                    delete from roster_checkpoint c using season s where c.season_id=s.id and s.id=?
                    and c.fetched_at<=now()-case when s.is_current then interval '7 days' else interval '30 days' end
                    """,scope.id());
            });
        }

        private Member load(HighlightlyImport.Season scope,HighlightlyRoster.Plan plan,long external) {
            var db=input.db();
            var saved=db.queryForList("""
                select profile::text as profile,statistics::text as stats,fetched_at from roster_checkpoint
                where season_id=? and external_id=?
                """,scope.id(),external);
            JsonNode profile;
            if (saved.isEmpty()) {
                var started=java.time.Instant.now();
                profile=roster.profile(external);
                db.update("insert into roster_checkpoint(season_id,external_id,profile,fetched_at) values(?,?,?::jsonb,?)",
                    scope.id(),external,profile.toString(),java.sql.Timestamp.from(input.api().originalTime(started)));
            } else {
                var at=((java.sql.Timestamp)saved.getFirst().get("fetched_at")).toInstant();
                if(at.isAfter(java.time.Instant.now())) throw new IllegalStateException("FUTURE_EVIDENCE");
                profile=input.json().readTree((String)saved.getFirst().get("profile"));
            }
            if (HighlightlyImport.id(profile.path("id"))!=external)
                throw new IllegalStateException("WRONG_PROFILE");
            String cached=saved.isEmpty()?null:(String)saved.getFirst().get("stats");
            JsonNode rows=cached==null?input.one("players/"+external+"/statistics",external).path("perCompetition")
                :input.json().readTree(cached);
            if (!rows.isArray()) throw new IllegalStateException("INVALID_STATISTICS");
            var mapped=statistics(scope.year(),plan,external,rows);
            if (cached==null) db.update("""
                update roster_checkpoint set statistics=?::jsonb,fetched_at=least(fetched_at,?)
                where season_id=? and external_id=?
                """,rows.toString(),java.sql.Timestamp.from(input.api().originalTime(java.time.Instant.now())),scope.id(),external);
            return new Member(external,profile.path("name").asString(),profile.path("position").asString(null),mapped);
        }

        Map<Long,Numbers> statistics(int year,HighlightlyRoster.Plan plan,long external,JsonNode rows) {
            String season=String.format(Locale.ROOT,"%02d/%02d",year%100,(year+1)%100);
            var result=new TreeMap<Long,Numbers>();
            for (var row:rows) {
                if (!"national league".equals(row.path("type").asString("")) ||
                        !season.equals(row.path("season").asString(""))) continue;
                var alias=new HighlightlyRoster.Club(HighlightlyRoster.text(row,"league"),HighlightlyRoster.text(row,"club"));
                if (plan.teams().values().stream().noneMatch(t->t.alias().league().equals(alias.league()))) continue;
                var team=plan.teams().values().stream().filter(t->t.alias().equals(alias)).findFirst()
                    .orElseThrow(()->new IllegalStateException("UNKNOWN_CLUB"));
                if (!team.players().contains(external) || result.put(team.team(),
                        new Numbers(stat(row,"/gamesPlayed"),stat(row,"/goals"),stat(row,"/assists")))!=null)
                    throw new IllegalStateException("AMBIGUOUS_STATISTICS");
            }
            // A registered substitute may have no league line. Absence proves no numeric value.
            for (var team:plan.teams().values()) if (team.players().contains(external))
                result.putIfAbsent(team.team(),new Numbers(null,null,null));
            return result;
        }

        private void publish(long season,long run,JsonNode proof,HighlightlyRoster.Plan plan,List<Member> members) {
            var db=input.db();
            var teams=new HashMap<Long,Long>();
            for (var entry:plan.teams().values()) {
                var team=input.ids().internal(ProviderIdentity.Kind.TEAM,"highlightly",entry.team());
                if ("MATCH".equals(proof.path("mode").asString(""))) {
                    teams.put(entry.team(),team);
                    continue;
                }
                int bound=db.update("""
                    insert into club_alias(provider,season_id,league_label,club_label,team_id,evidence)
                    values('highlightly',?,?,?,?,?)
                    on conflict(provider,season_id,league_label,club_label) do update set evidence=excluded.evidence
                    where club_alias.team_id=excluded.team_id
                    """,season,entry.alias().league(),entry.alias().label(),team,entry.evidence());
                if (bound!=1) throw new IllegalStateException("AMBIGUOUS_CLUB");
                teams.put(entry.team(),team);
            }
            db.update("delete from player_season_team where season_id=?",season);
            for (var member:members) {
                long id=input.player(member.external(),member.name(),"verified roster import "+run);
                db.update("update player set name=? where id=?",member.name(),id);
                member.teams().forEach((club,n)->db.update("""
                    insert into player_season_team(player_id,season_id,team_id,position,appearances,goals,assists)
                    values(?,?,?,?,?,?,?)
                    """,id,season,teams.get(club),member.position(),n.appearances(),n.goals(),n.assists()));
            }
            // Compare the actual provider IDs after binding, including members with no statistics.
            var published=new HashMap<Long,Set<Long>>();
            db.query("""
                select b.team_id,p.external_id from player_season_team b
                join player_source p on p.internal_id=b.player_id and p.provider='highlightly'
                where b.season_id=?
                """,rs->{ published.computeIfAbsent(rs.getLong(1),k->new HashSet<>()).add(rs.getLong(2)); },season);
            for (var registration:plan.teams().values()) {
                if (!registration.players().equals(published.get(teams.get(registration.team()))))
                    throw new IllegalStateException("ROSTER_MISMATCH");
            }
            db.update("insert into roster_evidence(import_id,registration) values(?,?::jsonb)",run,proof.toString());
        }
    }
}
