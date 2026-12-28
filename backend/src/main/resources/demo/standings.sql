INSERT INTO stage(season_id,name,group_code,has_table)
SELECT s.id,'Loại trực tiếp','KO',false FROM season s JOIN league l ON l.id=s.league_id
WHERE l.provider='demo' ON CONFLICT DO NOTHING;

INSERT INTO team(provider,external_id,name) VALUES
('demo',101,'Quảng Ninh'),('demo',102,'Thái Nguyên'),('demo',103,'Nam Định'),('demo',104,'Bắc Ninh'),
('demo',105,'Phú Thọ'),('demo',106,'Hà Nam'),('demo',201,'An Giang'),('demo',202,'Long An'),
('demo',203,'Bình Dương'),('demo',204,'Tây Ninh'),('demo',205,'Vĩnh Long'),('demo',206,'Đồng Tháp')
ON CONFLICT DO NOTHING;

INSERT INTO participation(season_id,team_id)
SELECT s.id,t.id FROM season s JOIN league l ON l.id=s.league_id
JOIN team t ON t.provider=l.provider AND t.external_id/100=l.external_id
WHERE l.provider='demo' ON CONFLICT DO NOTHING;

INSERT INTO import_run(provider,scope,generation,lease_until,completed_at,status)
SELECT 'demo','standings:'||g.id,1,now(),now(),'SUCCEEDED'
FROM stage g JOIN season s ON s.id=g.season_id JOIN league l ON l.id=s.league_id
WHERE l.provider='demo' AND g.has_table ON CONFLICT DO NOTHING;

INSERT INTO table_snapshot(stage_id,published_at,import_id)
SELECT g.id,make_timestamptz(s.start_year,12,27,15,0,0,'UTC'),r.id
FROM stage g JOIN season s ON s.id=g.season_id
JOIN import_run r ON r.scope='standings:'||g.id AND r.provider='demo' AND r.generation=1
ON CONFLICT(import_id) DO UPDATE SET confirmed_at=now();

-- Bảng A hiện tại giữ thứ tự chính thức khi bằng điểm. Đội thứ ba bị trừ 6 điểm.
WITH sample(special,pos,w,d,l,gf,ga,pts) AS (
    VALUES (true,1,3,1,2,9,7,10),(true,2,3,1,2,10,6,10),
           (true,3,3,3,0,8,5,6),(true,4,0,1,5,3,12,1),
           (false,1,4,1,1,11,4,13),(false,2,3,1,2,9,6,10),
           (false,3,2,1,3,6,9,7),(false,4,1,1,4,4,11,4)
)
INSERT INTO table_row(snapshot_id,team_id,rank,played,won,drawn,lost,goals_for,goals_against,goal_difference,points)
SELECT b.id,t.id,x.pos,6,x.w,x.d,x.l,x.gf,x.ga,x.gf-x.ga,x.pts
FROM table_snapshot b JOIN stage g ON g.id=b.stage_id JOIN season s ON s.id=g.season_id
JOIN league l ON l.id=s.league_id AND l.provider='demo'
JOIN sample x ON x.special=(s.is_current AND g.group_code='A')
JOIN team t ON t.provider=l.provider AND t.external_id=CASE
    WHEN g.group_code='B' THEN l.external_id*100+2+x.pos
    WHEN x.pos>2 THEN l.external_id*100+x.pos-2
    WHEN s.is_current THEN (l.external_id-1)*2+x.pos
    ELSE (l.external_id-1)*2+3-x.pos END
ON CONFLICT DO NOTHING;

INSERT INTO publication(provider,scope,import_id,fetched_at,source_updated_at,confirmed_at)
SELECT r.provider,r.scope,r.id,now(),b.published_at,b.confirmed_at
FROM table_snapshot b JOIN import_run r ON r.id=b.import_id WHERE r.provider='demo'
ON CONFLICT(provider,scope) DO UPDATE SET confirmed_at=excluded.confirmed_at;
