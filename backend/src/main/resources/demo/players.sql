INSERT INTO player(provider,external_id,name) VALUES ('demo',106,'Minh Quân')
ON CONFLICT DO NOTHING;

DELETE FROM player_season_team b USING player p, team t
WHERE b.player_id=p.id AND b.team_id=t.id AND p.provider='demo' AND t.provider='demo'
AND (p.external_id,t.external_id) IN ((104,3),(105,4));

WITH samples(pid,tid,pos,apps,g,a) AS (VALUES
 (101,1,'Tiền đạo',5,3,null::integer),(101,2,'Tiền đạo',3,2,0),
 (106,3,'Thủ môn',4,0,0),(102,1,'Tiền vệ',6,1,2),(103,2,'Hậu vệ',3,0,1),
 (104,2,'Tiền đạo',5,2,1),(105,1,'Tiền vệ',4,0,2))
INSERT INTO player_season_team
SELECT p.id,s.id,t.id,x.pos,x.apps,x.g,x.a FROM samples x
JOIN player p ON p.provider='demo' AND p.external_id=x.pid
JOIN team t ON t.provider='demo' AND t.external_id=x.tid
JOIN participation b ON b.team_id=t.id JOIN season s ON s.id=b.season_id
WHERE s.is_current OR x.pid IN (102,104)
ON CONFLICT DO NOTHING;

INSERT INTO import_run(provider,scope,generation,lease_until,completed_at,status)
VALUES ('demo','players',1,now(),now(),'SUCCEEDED') ON CONFLICT DO NOTHING;
INSERT INTO publication(provider,scope,import_id,fetched_at,confirmed_at)
SELECT provider,scope,id,now(),now() FROM import_run WHERE provider='demo' AND scope='players' AND generation=1
ON CONFLICT(provider,scope) DO UPDATE SET confirmed_at=now();
