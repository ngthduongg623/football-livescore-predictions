WITH samples(ext,league_id,year_no,day_local,kickoff,state,h,a,ph,pa) AS (
    VALUES
    (1,1,2026,date '2026-12-28',timestamptz '2026-12-28 17:30+07','FINISHED',1,1,4,3),
    (2,1,2026,'2026-12-28','2026-12-28 23:50+07','SCHEDULED',null,null,null,null),
    (3,1,2026,'2026-12-28',null,'POSTPONED',null,null,null,null),
    (4,2,2026,'2026-12-28','2026-12-28 16:00+07','FINISHED',2,0,null,null),
    (5,2,2026,'2026-12-28','2026-12-28 20:00+07','SCHEDULED',null,null,null,null),
    (6,2,2026,'2027-06-01','2027-06-01 01:00+07','SCHEDULED',null,null,null,null),
    (7,1,2025,'2025-10-21','2025-10-21 19:00+07','FINISHED',0,0,null,null),
    (8,2,2025,'2026-02-10',null,'CANCELLED',null,null,null,null),
    (9,1,2026,'2026-12-27','2026-12-27 18:30+07','SUSPENDED',1,0,null,null),
    (10,2,2026,'2026-12-29',null,'SCHEDULED',null,null,null,null),
    (11,1,2026,'2026-12-20','2026-12-20 18:00+07','FINISHED',1,1,null,null),
    (12,1,2026,'2026-12-13','2026-12-13 18:00+07','FINISHED',2,0,null,null),
    (14,1,2026,'2026-12-06','2026-12-06 18:00+07','FINISHED',0,1,null,null),
    (15,1,2026,'2026-11-29','2026-11-29 18:00+07','FINISHED',2,0,null,null),
    (16,1,2026,'2026-11-22','2026-11-22 18:00+07','FINISHED',1,0,null,null),
    (17,2,2026,'2026-12-19','2026-12-19 18:00+07','FINISHED',2,1,null,null),
    (18,2,2026,'2026-12-12','2026-12-12 18:00+07','FINISHED',1,1,null,null)
)
INSERT INTO fixture(provider,external_id,season_id,stage_id,round,home_id,away_id,kickoff_at,
    scheduled_date,schedule_zone,status,home_goals,away_goals,home_pen,away_pen)
SELECT 'demo',x.ext,s.id,g.id,'Vòng ' || x.ext,ht.id,at.id,x.kickoff,x.day_local,'Asia/Ho_Chi_Minh',
       x.state,x.h,x.a,x.ph,x.pa
FROM samples x
JOIN league l ON l.provider='demo' AND l.external_id=x.league_id
JOIN season s ON s.league_id=l.id AND s.start_year=x.year_no
JOIN stage g ON g.season_id=s.id AND g.group_code='A'
JOIN team ht ON ht.provider=l.provider AND ht.external_id=2*x.league_id-(x.ext%2)
JOIN team at ON at.provider=l.provider AND at.external_id=2*x.league_id-1+(x.ext%2)
ON CONFLICT(provider,external_id) DO UPDATE SET kickoff_at=excluded.kickoff_at,
    scheduled_date=excluded.scheduled_date,status=excluded.status,home_goals=excluded.home_goals,
    away_goals=excluded.away_goals,home_pen=excluded.home_pen,away_pen=excluded.away_pen;

INSERT INTO import_run(provider,scope,generation,lease_until,completed_at,status)
VALUES ('demo','fixtures',1,now(),now(),'SUCCEEDED') ON CONFLICT DO NOTHING;

INSERT INTO publication(provider,scope,import_id,fetched_at,confirmed_at)
SELECT provider,scope,id,now(),now() FROM import_run WHERE provider='demo' AND scope='fixtures' AND generation=1
ON CONFLICT(provider,scope) DO UPDATE SET confirmed_at=now();
