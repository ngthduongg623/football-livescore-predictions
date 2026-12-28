INSERT INTO player(provider,external_id,name)
VALUES ('demo',101,'Minh Quân'),('demo',102,'Anh Tú'),('demo',103,'Đức Long'),
       ('demo',104,'Hoàng Nam'),('demo',105,'Tuấn Kiệt')
ON CONFLICT(provider,external_id) DO UPDATE SET name=excluded.name;

DELETE FROM match_event WHERE fixture_id IN (SELECT id FROM fixture WHERE provider='demo' AND external_id=1);

WITH timeline(seq,half,m,extra,kind,home,p,related,revoked) AS (
    VALUES (1,'FIRST_HALF',45,2,'GOAL',true,101,102,false),
           (2,'SECOND_HALF',50,0,'SUBSTITUTION',false,103,104,false),
           (3,'SECOND_HALF',50,0,'YELLOW_CARD',true,102,null,false),
           (4,'SECOND_HALF',67,0,'GOAL',true,105,null,true),
           (5,'SECOND_HALF',83,0,'GOAL',false,103,null,false)
)
INSERT INTO match_event(fixture_id,event_key,period,minute,added_minute,ordinal,kind,team_id,player_id,related_player_id,revoked)
SELECT f.id,'demo-'||e.seq,e.half,e.m,e.extra,e.seq,e.kind,
       CASE WHEN e.home THEN f.home_id ELSE f.away_id END,p.id,r.id,e.revoked
FROM fixture f CROSS JOIN timeline e
JOIN player p ON p.provider='demo' AND p.external_id=e.p
LEFT JOIN player r ON r.provider='demo' AND r.external_id=e.related
WHERE f.provider='demo' AND f.external_id=1;

INSERT INTO match_stats(fixture_id,team_id,possession_pct,shots,shots_on_target,corners,yellow_cards,red_cards)
SELECT f.id,v.team_id,NULL,v.shots,v.target,v.corners,v.yellow,0
FROM fixture f CROSS JOIN LATERAL (VALUES (f.home_id,14,6,7,1),(f.away_id,9,3,4,0)) v(team_id,shots,target,corners,yellow)
WHERE f.provider='demo' AND f.external_id=1
ON CONFLICT(fixture_id,team_id) DO UPDATE SET possession_pct=NULL,shots=excluded.shots,
    shots_on_target=excluded.shots_on_target,corners=excluded.corners,yellow_cards=excluded.yellow_cards,red_cards=0;

INSERT INTO import_run(provider,scope,generation,lease_until,completed_at,status)
SELECT provider,'details:'||id,1,now(),now(),'SUCCEEDED' FROM fixture WHERE provider='demo' AND status='FINISHED'
ON CONFLICT DO NOTHING;
INSERT INTO publication(provider,scope,import_id,fetched_at,confirmed_at)
SELECT provider,scope,id,now(),now() FROM import_run WHERE provider='demo' AND scope LIKE 'details:%' AND generation=1
ON CONFLICT(provider,scope) DO UPDATE SET confirmed_at=now();
