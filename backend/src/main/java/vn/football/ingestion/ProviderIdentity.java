package vn.football.ingestion;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public record ProviderIdentity(JdbcTemplate db) {
    public enum Kind { LEAGUE, TEAM, PLAYER, FIXTURE;
        String table() { return name().toLowerCase(java.util.Locale.ROOT)+"_source"; }
    }

    public void bind(Kind kind,String provider,long external,long internal,String evidence) {
        if (evidence==null || evidence.isBlank()) throw new IllegalArgumentException("EVIDENCE_REQUIRED");
        int count=db.update("insert into "+kind.table()+
            "(provider,external_id,internal_id,evidence) values(?,?,?,?) on conflict do nothing",
            provider,external,internal,evidence);
        if (count==0 && !Long.valueOf(internal).equals(internal(kind,provider,external)))
            throw new IllegalStateException("IDENTITY_CONFLICT");
    }

    public Long internal(Kind kind,String provider,long external) {
        return db.queryForList("select internal_id from "+kind.table()+" where provider=? and external_id=?",
                Long.class,provider,external).stream().findFirst().orElse(null);
    }

    public Long external(Kind kind,String provider,long internal) {
        return db.queryForList("select external_id from "+kind.table()+" where provider=? and internal_id=?",
                Long.class,provider,internal).stream().findFirst().orElse(null);
    }

    public void bindExistingFixture(long external,long season,long stage,String round,long home,long away,Instant kickoff) {
        Long linked=internal(Kind.FIXTURE,"highlightly",external);
        if (linked!=null) {
            // Kickoff can move. A change of participants or competition requires a new verification.
            var matching=db.queryForList("""
                select id from fixture where id=? and season_id=? and stage_id=? and round=?
                    and home_id=? and away_id=? for update
                """,Long.class,linked,season,stage,round,home,away);
            if (matching.isEmpty()) throw new IllegalStateException("IDENTITY_CONFLICT");
            return;
        }
        var matches=db.queryForList("""
            select f.id from fixture f join fixture_kickoff_history h on h.fixture_id=f.id
            where f.provider='api-football' and f.season_id=? and f.stage_id=? and f.round=?
            and f.home_id=? and f.away_id=? and h.kickoff_at=?
            """,Long.class,season,stage,round,home,away,kickoff==null?null:Timestamp.from(kickoff));
        if (matches.size()>1) throw new IllegalStateException("IDENTITY_CONFLICT");
        if (matches.size()==1) bind(Kind.FIXTURE,"highlightly",external,matches.getFirst(),"scope, round, sides and kickoff history");
        else if (db.queryForObject("""
            select exists(select from fixture where provider='api-football' and season_id=? and stage_id=?
                and home_id=? and away_id=? and round=?)
            """,Boolean.class,season,stage,home,away,round)) throw new IllegalStateException("IDENTITY_INCOMPLETE");
    }

    // Only verified internal league, stage and team IDs may enter this comparison.
    public long matchFixture(long league,int year,long stage,String round,long home,long away,Instant kickoff) {
        if (kickoff==null || round==null || round.isBlank()) throw new IllegalStateException("IDENTITY_INCOMPLETE");
        var ids=db.queryForList("""
            select f.id from fixture f join season s on s.id=f.season_id
            join fixture_kickoff_history h on h.fixture_id=f.id
            where s.league_id=? and s.start_year=? and f.stage_id=? and f.round=?
              and f.home_id=? and f.away_id=? and h.kickoff_at=?
            """,Long.class,league,year,stage,round,home,away,Timestamp.from(kickoff));
        if(ids.size()!=1) throw new IllegalStateException("IDENTITY_CONFLICT");
        return ids.getFirst();
    }
}
