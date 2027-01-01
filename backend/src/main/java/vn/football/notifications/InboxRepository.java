package vn.football.notifications;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.json.JsonMapper;
import vn.football.security.SessionRepository;
import vn.football.security.SessionRepository.Session;
import vn.football.api.ApiExceptionHandler.Failure;

@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
@Repository
public class InboxRepository {
    private final JdbcTemplate db;
    private final SessionRepository sessions;
    private final JsonMapper json;
    public InboxRepository(JdbcTemplate db,SessionRepository sessions,JsonMapper json) {
        this.db=db;this.sessions=sessions;this.json=json;
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Object list(Session s,UUID before,int limit) {
        if(limit<1||limit>50)throw new Failure(400);
        var owner=s.accountId();
        Long seq=Long.MAX_VALUE;
        if(before!=null)seq=db.queryForList("select seq from inbox_item where account_id=? and id=?",Long.class,owner,before)
            .stream().findFirst().orElseThrow(()->new Failure(400));
        var items=db.query("""
            select i.id,i.seq,i.read_at,i.expires_at,i.created_at,e.fixture_id,e.provider,e.kind,e.confirmed_at,
              e.context,e.after_state from inbox_item i join football_event e on e.id=i.event_id
            where i.account_id=? and i.expires_at>now() and i.seq<? order by i.seq desc limit ?
            """,(rs,n)->{
                var item=json.readTree(rs.getString("context")).deepCopy();
                var obj=(tools.jackson.databind.node.ObjectNode)item;
                var kind=EventKind.valueOf(rs.getString("kind"));
                obj.put("id",rs.getString("id")).put("seq",rs.getLong("seq")).put("fixtureId",rs.getString("fixture_id"))
                   .put("provider",rs.getString("provider")).put("kind",kind.name()).put("label",kind.label())
                   .put("confirmedAt",rs.getTimestamp("confirmed_at").toInstant().toString())
                   .put("createdAt",rs.getTimestamp("created_at").toInstant().toString())
                   .put("expiresAt",rs.getTimestamp("expires_at").toInstant().toString());
                var read=rs.getTimestamp("read_at");
                obj.put("readAt",read==null?null:read.toInstant().toString());
                obj.set("change",json.readTree(rs.getString("after_state")));
                return obj;
            },owner,seq,limit+1);
        var data=new HashMap<String,Object>();
        data.put("viewId",s.viewId());
        data.put("nextCursor",items.size()>limit?items.get(limit-1).get("id").asString():null);
        data.put("items",items.stream().limit(limit).toList());
        data.putAll(db.queryForMap("""
            select count(*) as "unreadCount", min(expires_at) as "nextUnreadExpiry"
            from inbox_item where account_id=? and expires_at>now() and read_at is null
            """,owner));
        var meta=db.queryForMap("""
            with followed as (
                select f.id,f.season_id,f.provider,
                  f.status in ('FIRST_HALF','HALF_TIME','SECOND_HALF','EXTRA_TIME','PENALTIES') live,
                  f.status='SCHEDULED' and f.kickoff_at between now()-interval '6 hours' and now()+interval '30 minutes' upcoming
                from fixture f join season s on s.id=f.season_id
                where exists(select from favorite_fixture where account_id=? and fixture_id=f.id)
                   or exists(select from favorite_team where account_id=? and team_id in (f.home_id,f.away_id))
                   or exists(select from favorite_league l where account_id=? and l.league_id=s.league_id)
                   or exists(select from inbox_item i join football_event e on e.id=i.event_id
                             where i.account_id=? and i.expires_at>now() and e.fixture_id=f.id)
            ), relevant as (
                select * from followed where live or upcoming or not exists(select from followed where live or upcoming)
            ), scopes as (
                select distinct case when provider='demo' then 'fixtures' else 'fixtures:'||season_id end scope,
                    live or upcoming required from relevant
                union select 'details:'||id,live from relevant where live or not upcoming
            ), active as (
                select p.*,exists(
                    select from import_run failed where failed.provider=p.provider and failed.scope=p.scope
                    and failed.id>p.import_id and failed.status='FAILED'
                ) as disconnected from publication p where p.provider='demo' or exists (
                    select from import_run r join provider_batch b using(batch_id)
                    where r.id=p.import_id and b.provider=p.provider and b.status='ACTIVE'
                ) or (p.provider='api-football' and not exists(select from provider_batch where status='ACTIVE'))
            )
            select now() as "serverTime",min(p.confirmed_at) as "confirmedAt",
                coalesce(bool_or((s.required and p.confirmed_at is null)
                    or p.disconnected or p.confirmed_at<now()-interval '120 seconds'),count(*)>0) as stale
            from scopes s left join active p using(scope)
            """,owner,owner,owner,owner);
        return Map.of("data",data,"meta",meta);
    }
    @Transactional
    public void read(Session s,UUID id) {
        sessions.lockCurrent(s);
        if(db.update("update inbox_item set read_at=coalesce(read_at,statement_timestamp()) where account_id=? and id=? and expires_at>statement_timestamp()",
            s.accountId(),id)==0)throw new Failure(404);
    }
    @Transactional
    public void readAll(Session s,UUID op) {
        sessions.lockCurrent(s);
        db.update("insert into account_inbox(account_id) values(?) on conflict do nothing",s.accountId());
        var through=db.queryForObject("select last_seq from account_inbox where account_id=? for update",Long.class,s.accountId());
        if(db.update("insert into read_operation(sid,operation_id,through_seq) values(?,?,?) on conflict do nothing",s.sid(),op,through)==1)
            db.update("update inbox_item set read_at=statement_timestamp() where account_id=? and seq<=? and read_at is null and expires_at>statement_timestamp()",s.accountId(),through);
    }
}
