INSERT INTO league(provider,external_id,name,country)
VALUES ('demo',1,'Giải mẫu Bắc','Việt Nam'), ('demo',2,'Giải mẫu Nam','Việt Nam')
ON CONFLICT(provider,external_id) DO UPDATE SET name=excluded.name,country=excluded.country;

INSERT INTO season(league_id,start_year,starts_on,ends_on,label,is_current)
SELECT id, y, make_date(y,8,1), make_date(y+1,5,31), y || '/' || (y+1), y=2026
FROM league CROSS JOIN generate_series(2025,2026) y WHERE provider='demo'
ON CONFLICT(league_id,start_year) DO NOTHING;

INSERT INTO stage(season_id,name,group_code)
SELECT s.id,'Vòng bảng',g FROM season s JOIN league l ON l.id=s.league_id
CROSS JOIN (VALUES ('A'),('B')) groups(g) WHERE l.provider='demo'
ON CONFLICT DO NOTHING;

INSERT INTO team(provider,external_id,name)
VALUES ('demo',1,'Hà Nội'), ('demo',2,'Hải Phòng'), ('demo',3,'Cần Thơ'), ('demo',4,'Đồng Nai')
ON CONFLICT(provider,external_id) DO NOTHING;

INSERT INTO participation(season_id,team_id)
SELECT s.id,t.id FROM season s JOIN league l ON l.id=s.league_id
JOIN team t ON t.provider=l.provider AND (t.external_id+1)/2=l.external_id
WHERE l.provider='demo' ON CONFLICT DO NOTHING;

INSERT INTO import_run(provider,scope,generation,lease_until,completed_at,status)
VALUES ('demo','catalog',1,now(),now(),'SUCCEEDED') ON CONFLICT DO NOTHING;

INSERT INTO publication(provider,scope,import_id,fetched_at,confirmed_at)
SELECT provider,scope,id,now(),now() FROM import_run WHERE provider='demo' AND scope='catalog' AND generation=1
ON CONFLICT(provider,scope) DO UPDATE SET confirmed_at=now();
