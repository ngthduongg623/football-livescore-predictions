# Hướng dẫn kiểm chứng sau khi triển khai

## Chạy demo 001 và 002 trên máy cá nhân

Chỉ cần `compose.yaml` mặc định. Lệnh dưới đây chạy cả phần bóng đá, tài khoản
và yêu thích bằng dữ liệu mẫu, không cần khóa API. Để trống cổng 3000 và 8025.

Mở Docker Desktop và PowerShell tại thư mục gốc repo. Nếu chưa có `.env`,
sao chép từ `.env.example` rồi đặt `POSTGRES_PASSWORD`. Giữ nguyên thông tin
đăng nhập nếu volume đã có dữ liệu. Dừng các tiến trình phát triển trước khi chạy.

```powershell
docker compose up -d --build --wait
docker compose ps
```

Mở [lịch mẫu](http://localhost:3000/?date=2026-12-28) hoặc
[mô phỏng](http://localhost:3000/simulations). Kiểm tra
[API giải đấu](http://localhost:3000/api/v1/leagues) qua cùng cổng.
Chế độ này chỉ cần Docker Compose. Next.js chuyển tiếp API đến
`backend:8080` trong mạng Docker. Spring Boot dùng hồ sơ demo với
`db:5432/football_demo`. Backend và PostgreSQL chỉ chạy trong mạng Docker.

1. Trên lịch ngày 28/12/2026, chọn một trận và thử lưu trận khi chưa đăng nhập.
2. Đăng ký bằng địa chỉ thử nghiệm. Mở [Mailpit](http://127.0.0.1:8025)
   để lấy liên kết xác thực, đặt mật khẩu rồi đăng nhập trên `localhost:3000`.
3. Lưu lại trận hoặc đội và mở [Yêu thích cùng ngày](http://localhost:3000/favorites?date=2026-12-28).
   Tải lại trang để kiểm tra lựa chọn đã lưu. Trận mô phỏng không hỗ trợ lưu.

Trong `docker compose ps -a`, dịch vụ `keygen` kết thúc với mã 0 sau khi
chuẩn bị khóa JWT là bình thường. Bốn dịch vụ còn lại cần ở trạng thái `healthy`.

Xem nhật ký bằng `docker compose logs --tail 100`. Dùng `docker compose down`
để dừng hoặc chuyển sang chạy cục bộ và giữ lại volume dữ liệu.

## Dữ liệu lịch sử Free trên Docker

Chạy từ gốc repo. Đặt `API_FOOTBALL_KEY` trong `.env` cùng cấu hình PostgreSQL.
Không đưa tệp này vào Git, trình duyệt, nhật ký hoặc ảnh Docker. Chỉ dịch vụ
tải trong chế độ Free được cấp khóa này qua Docker secrets.
Giữ volume PostgreSQL khi chuyển chế độ. Các lệnh dưới đây dùng PowerShell.

```powershell
docker compose -f compose.yaml -f compose.free.yaml run --rm --no-deps download
docker compose -f compose.yaml -f compose.free.yaml up -d --build --wait
docker compose ps
```

Nếu đã có bộ đệm `.football-free`, có thể bỏ bước tải. Có thể tải bằng
Node.js 24 trên máy bằng lệnh `node --env-file=.env backend/free.mjs`.
Sau khi bổ sung dữ liệu cho dịch vụ đang chạy, khởi động lại backend bằng
`docker compose -f compose.yaml -f compose.free.yaml restart backend`.
Không chạy đồng thời nhiều bộ tải cùng khóa. Bộ tải đọc /status, giới hạn
100 lượt/ngày theo số lượt đã dùng, giãn cách các lần gọi và dùng lại các
phản hồi đã lưu. Nếu hết lượt, chạy lại sau khi hạn mức được cấp lại.

Mở [lịch Free](http://localhost:3000/?date=2024-08-17) hoặc
[mùa trước](http://localhost:3000/?date=2023-08-12). Dữ liệu là ảnh chụp
hai mùa 2023/24 và 2024/25. Mặc định dùng ngày có trận theo giờ Việt Nam.
Với từng cặp, bộ tải chọn trận FT đầu tiên để lấy diễn biến và thống kê.
Các trận chưa có chi tiết chỉ có thông tin trận, không quy đổi số thiếu thành 0.
Mẫu cầu thủ Premier League dùng để kiểm tra quyền, không công bố đội hình một phần.
Xem `.football-free/access.json` để phân biệt dữ liệu đã tải, bị chặn và chưa thử.
Chạy `node --test backend/free.test.mjs` để kiểm tra ngân sách. Với Chromium đã cài,
từ frontend chạy `node tests/free-smoke.mjs` để kiểm tra dịch vụ đang chạy.

```powershell
docker compose -f compose.yaml -f compose.free.yaml run --rm --no-deps -e SPRING_PROFILES_ACTIVE=free,coverage backend
```

Đọc `backend/target/reports/free-coverage.json`. Free dùng schema
`free_archive` của football và không được tính là đạt nghiệm thu chuẩn.
Lệnh kiểm tra nghiêm ngặt trả mã khác 0 cho dữ liệu lịch sử.
`/api/v1/health` xác nhận kết nối dịch vụ và trả mode, độc lập với việc
danh mục đã được công bố hay chưa. Khi danh mục chưa sẵn sàng, /leagues trả 503.

## Chạy thăm dò T144 trên Docker

Chạy riêng từ gốc repo với `HIGHLIGHTLY_API_KEY` và cấu hình PostgreSQL
trong `.env`. Overlay cuối đổi tên volume cố định của Compose gốc. Không
chạy hai bản probe song song. Giữ volume để bảo toàn lịch sử hạn mức.
Đợt bình thường có thể dùng 50 lượt, chưa tính lần thử lại. Nếu nhiều
môi trường dùng chung khóa, số lượt còn lại phụ thuộc cả các môi trường đó.

```powershell
$probe = @('-p','hly001probe','-f','compose.yaml','-f','compose.real.yaml','-f','compose.probe.yaml')
docker compose @probe build backend
if ($LASTEXITCODE -ne 0) { throw 'Không dựng được backend' }
docker compose @probe up -d --wait db
if ($LASTEXITCODE -ne 0) { throw 'DB chưa sẵn sàng' }
docker compose @probe run --rm --no-deps backend
if ($LASTEXITCODE -ne 0) { throw 'Không dùng lại báo cáo cũ' }
Get-Content backend/target/reports/probe-report.json -Raw | ConvertFrom-Json | Select-Object checkedAt,stopReason
docker compose @probe stop db
```

Đọc từng cặp trong báo cáo theo [hợp đồng](contracts/highlightly.md).
Hồ sơ probe không kích hoạt đồng bộ. Dừng tại đây khi làm T144.

Khi cần khảo sát bổ sung đội hình trận, dùng cùng DB đang quản lý hạn mức, không
chạy đồng thời hai project. Với DB thăm dò đã sẵn sàng và ảnh mới, thay
lệnh run ở trên bằng lệnh sau. Dự trù 60 lượt trước retry cho 10 cặp.

```powershell
docker compose @probe run --rm --no-deps -e FOOTBALL_REPORT_DIR=/reports/discovery backend --discovery
```

Xem `backend/target/reports/discovery/probe-report.json`. Chế độ này bỏ qua
hai trận kết thúc đầu trên trang mẫu, kiểm tra trận thứ ba, đội hình và hồ sơ.
`profileVerified` chỉ kiểm tra ID hồ sơ và tên có dữ liệu. `lineupCandidates`
liệt kê ID ứng viên theo đội. Không dùng báo cáo này thay cho coverage.

## Chế độ Real trên Docker

Real dùng Highlightly. Free tiếp tục đọc kho API-Football. Chỉ đặt
`HIGHLIGHTLY_API_KEY` trong `.env` ở gốc repo cho backend qua Compose secret.
Không in giá trị, đưa vào frontend hoặc gửi báo cáo chứa dữ liệu thô lên Git.
Mặc định `REAL_SYNC_ENABLED=false`. Chọn Docker hoặc local và chạy tuần tự.
Không dùng nhiều DB để vượt ngân sách của cùng khóa.

**Quyền vận hành.** Các lệnh ghi dưới đây chỉ dành cho DB diễn tập riêng.
Overlay `compose.production.yaml` luôn tắt đồng bộ kể cả khi máy chủ có
`REAL_SYNC_ENABLED=true`. Tiến trình web production chỉ đọc dữ liệu bóng đá.
`RealSyncGuard` từ chối bật đồng bộ, chuyển hoặc hoàn tác trong hồ sơ production
với `READ_ONLY_PRODUCTION`. Giữ quyền tối thiểu của vai trò web. Chạy
`.\scripts\test-compose-auth.ps1 -ProductionChecks` để thử cấu hình và quyền SQL.
Không dùng tài khoản Flyway làm tài khoản web.

### Kiểm tra báo cáo cho Docker và local

Chạy từ gốc repo trong một phiên PowerShell. Script thử dùng dữ liệu cố định.
Chỉ tiếp tục khi xác nhận đúng UUID vừa chạy, mã thoát 0, trong vòng 15 phút,
đúng 10 cặp và cả năm mục mỗi cặp còn hạn, đều PASS. Backend kiểm tra lại
bản lưu trong PostgreSQL, phiên bản dữ liệu và ID trước khi chuyển.

```powershell
$ErrorActionPreference = 'Stop'
. .\scripts\assert-highlightly-coverage.ps1
.\scripts\test-highlightly-coverage.ps1
```

Tạo batch mới sau khi áp dụng V24 nếu batch cũ dùng schema trước V24.
Không bắt buộc chuẩn bị tệp đăng ký. Khi thiếu tệp, kiểm tra `mode=MATCH`
và `matchId` trùng trận mẫu lịch, ID hai đội, hồ sơ có số liệu và nhãn
“Đội hình chưa đầy đủ”. Không bỏ qua tệp có lỗi hoặc thay bản đầy đủ bằng mẫu.

Nếu đã lưu phản hồi standings và matches trong `backend/target/highlightly-check`,
chạy `node scripts/prepare-registrations.mjs` từ gốc dự án để tạo bản nháp ở
`backend/target/registration-drafts`. Lệnh chạy ngoại tuyến và giữ nguyên tệp đã có.
Các trang lịch có thể thiếu đội play-off. Kiểm tra đủ đội, bí danh dùng trong thống kê,
đợt đăng ký, bổ sung, liên kết ID và thời điểm nguồn trước khi đưa vào thư mục
registrations. Bản nháp chưa đủ điều kiện chạy coverage. Sao lưu chứng từ ngoài
`target` trước khi chạy Maven clean.

Các nguồn đối chiếu đã tìm ngày 01/01/2027

- Premier League công bố [đầu mùa 2025/26](https://www.premierleague.com/en/news/4407896),
  [cập nhật 2025/26](https://www.premierleague.com/en/news/4580687) và
  [đầu mùa 2026/27](https://www.premierleague.com/en/news/4706139/consulta-todos-los-planteles-de-la-premier-league-202627/).
  Kiểm tra cả danh sách U21.
- [La Liga](https://www.laliga.com/fichajes/laliga-easports) và
  [Ligue 1](https://ligue1.com/fr/articles/l1_article_5130-mercato-le-tour-des-effectifs)
  có dữ liệu chuyển nhượng. [Serie A](https://img.legaseriea.it/vimages/68e3d123/C.S.%2034%20-%20NUMERAZIONI%20SERIE%20A%20ENILIVE%2025-26.pdf)
  công bố số áo. [Bundesliga](https://www.bundesliga.com/en/bundesliga/player/)
  có danh mục cầu thủ. Các trang này chưa chứng minh đủ mọi đợt đăng ký.
- [Tra cứu cầu thủ Highlightly](https://highlightly.net/football-api/documentation/players/)
  để tìm ứng viên. Cần chứng từ cho từng liên kết sourceId với id.
  Không suy ra từ tên, số áo hoặc việc thi đấu.

Để nhập đủ mùa, chuẩn bị `backend/target/reports/registrations/<leagueId>-<season>.json` theo
[mẫu bằng chứng đăng ký](../../backend/src/test/resources/provider/highlightly/README.md).
Với dữ liệu cũ, đặt `identities.json` cùng cấp thư mục registrations. Mỗi phần tử
trong mảng có `kind` (TEAM hoặc PLAYER), `internal` (ID nội bộ cũ), `external`
(ID Highlightly) và `evidence` xác minh liên kết. Không suy từ tên. Xác nhận đủ
biên từng mùa trong `backend/src/main/resources/highlightly/seasons.json` trước khi chạy.

Để tiết kiệm lượt, coverage kiểm tra đầu vào của cả 10 cặp trước khi gửi
yêu cầu đầu tiên. Khi báo `REGISTRATION_INCOMPLETE`, xem lỗi riêng trong
`rows[].checks.roster.error`. Sửa đủ đầu vào rồi tiếp tục cùng batch OPEN với runId mới
nếu danh mục và DB gốc chưa thay đổi. Bộ nhập vẫn phải đối chiếu chính xác
ID đội và cầu thủ khi có phản hồi. Một bộ tệp hợp lệ về cấu trúc chưa đủ để PASS.

### Chạy coverage và Real trên Docker

Dùng volume **hly001rehearsal_pg19** đã phục hồi từ bản sao Real được phép
kiểm thử, DB football, PostgreSQL 19. Overlay yêu cầu volume tồn tại. Dừng các
tiến trình ghi dữ liệu bóng đá. Giữ volume suốt diễn tập, kể cả khi đổi chế độ.
Để kiểm tra nguồn riêng trên DB thăm dò T144, thay `$real` bằng tham số
`$probe` của T144 trong các lệnh chuẩn bị và coverage. Khi đó dừng trước kích hoạt.
Báo cáo và batch thuộc đúng DB đã tạo chúng.

```powershell
$real = @('-p','hly001rehearsal','-f','compose.yaml','-f','compose.real.yaml','-f','compose.rehearsal.yaml')
$env:REAL_SYNC_ENABLED = 'false'
docker compose @real build backend
if ($LASTEXITCODE) { throw 'Build failed' }
docker compose @real up -d --wait db
if ($LASTEXITCODE) { throw 'DB unavailable' }
$path = 'backend/target/reports/coverage-report.json'
$resume = ''
```

Mỗi lần chạy khối sau tạo UUID mới. Sau lỗi, đọc tệp theo UUID, xem
`remaining`, `rows.error` và `rows.checks`. Khi đủ lượt, đặt `$resume` bằng
`batchId` của đợt OPEN để dùng lại các tập trang hoàn chỉnh còn hạn trên cùng
DB. Nếu thay danh mục hoặc bản gốc, tạo đợt mới bằng `$resume = ''`.
Khi nhận `BASE_CHANGED`, bỏ UUID tiếp tục, kiểm tra lại danh mục, ánh xạ và
bản sao, rồi tạo runId và batch mới. Backend kiểm tra trước khi đọc cache,
trước khi dùng lượt API và đối chiếu lại dưới khóa khi kích hoạt.
`FUTURE_EVIDENCE` và `EXPIRED_EVIDENCE` yêu cầu xác minh lại mốc nguồn.
Xem `checks.details.attempts` để tìm ID trận và danh sách trường thiếu
của từng lần thử. Đối chiếu `requiredTeamIds` với `registeredTeamIds` trong
bằng chứng roster. Khi nhập đủ mùa, đội chỉ đá play-off vẫn cần hồ sơ đăng ký và không được
tính vào bảng chính. Không dùng báo cáo cũ thiếu các tập ID này.

Giữ 5 lượt dự phòng, tối đa 100 lượt trong 24 giờ và tuân thủ Retry-After.
Không dùng báo cáo thăm dò hoặc tệp của lần trước để kích hoạt.

```powershell
$coverageId = [guid]::NewGuid().ToString()
$started = [DateTimeOffset]::UtcNow
docker compose @real run --rm --no-deps -e SPRING_PROFILES_ACTIVE=coverage -e "FOOTBALL_COVERAGE_RUN_ID=$coverageId" -e "FOOTBALL_COVERAGE_RESUME=$resume" backend
$code = $LASTEXITCODE
$report = Get-Content "backend/target/reports/coverage-$coverageId.json" -Raw -Encoding UTF8 | ConvertFrom-Json
$report | Select-Object runId,batchId,checkedAt,remaining,passed,error
$report.quota | Format-List
if ($report.providerQuota) { $report.providerQuota | Format-List }
$report.rows | Format-Table leagueId,season,period,error
Assert-HighlightlyCoverage $path $code $coverageId $started
```

`quota.usedTodayVN` đếm yêu cầu ghi trên DB này từ 00:00 giờ Việt Nam.
`used24h` dùng cửa sổ trượt. Hai số này có thể khác số trên dashboard.
`providerBound` là giới hạn còn lại lưu trên DB sau khi trừ lượt, có mốc
`observedAt` và hết hiệu lực sau 24 giờ. `remaining` áp dụng cả giới hạn
cục bộ và thời gian chờ. `spendable` đã trừ dự phòng. Nếu có phản hồi
chứa [header hạn mức Highlightly](https://highlightly.net/football-api/documentation/getting-started/pagination/),
`providerQuota` ghi số liệu từ phản hồi gần nhất của lần chạy.
Không gọi riêng API để lấy số liệu này hoặc tự đặt lại ngân sách lúc nửa đêm.

Chỉ sau PASS và đối chiếu T165–T168 trên bản sao, chạy riêng khối kích hoạt.
Ghi lại batchId để hoàn tác. Lần khởi động sau dùng runId đã kích hoạt.

```powershell
Assert-HighlightlyCoverage $path $code $coverageId $started
$batchId = $report.batchId
docker compose @real run --rm --no-deps -e "FOOTBALL_COVERAGE_RUN_ID=$coverageId" backend --spring.main.web-application-type=none --football.ingestion.enabled=false --football.switch.action=activate
if ($LASTEXITCODE) { throw 'Activation failed' }
$env:FOOTBALL_COVERAGE_RUN_ID = $coverageId
$env:REAL_SYNC_ENABLED = 'true'
docker compose @real up -d --wait --build
```

Nếu đối chiếu sai, dừng đồng bộ và khôi phục ảnh dữ liệu cùng publication.
Kiểm tra lại hai tài khoản, mục lưu mới và mục ngoài phạm vi sau hoàn tác.

```powershell
$env:REAL_SYNC_ENABLED = 'false'
docker compose @real stop backend
if ($LASTEXITCODE) { throw 'Stop failed' }
docker compose @real run --rm --no-deps backend --spring.main.web-application-type=none --football.ingestion.enabled=false --football.switch.action=rollback "--football.switch.batch=$batchId"
if ($LASTEXITCODE) { throw 'Rollback failed' }
$env:FOOTBALL_COVERAGE_RUN_ID = ''
docker compose @real up -d --wait
```

## Phát triển cục bộ

Khởi đầu mỗi cửa sổ PowerShell tại thư mục gốc repo. Cần JDK 21,
Node.js 24.15+ dòng 24, npm, Docker với Compose và trình duyệt Chromium của
Playwright. Dùng cơ sở dữ liệu kiểm thử riêng để kiểm tra dữ liệu mẫu.

## 1. Chuẩn bị và chạy cục bộ

Tạo cấu hình cục bộ từ tệp ví dụ dự kiến nếu chưa có.

```powershell
if (-not (Test-Path -LiteralPath .env)) {
    Copy-Item -LiteralPath .env.example -Destination .env -ErrorAction Stop
}
```

Đặt `POSTGRES_DB=football`, `POSTGRES_USER` và `POSTGRES_PASSWORD` trong `.env`
ở gốc dự án. Cấu hình Spring Boot đọc cùng tệp qua hồ sơ local, kết nối localhost
cổng `POSTGRES_PORT` (mặc định 5432, lần kiểm tra này dùng 5433). Chỉ cấp
`HIGHLIGHTLY_API_KEY` ở backend khi dùng dữ liệu thật. Hồ sơ local đọc được khóa
trong tệp `.env` ở gốc. Không đưa khóa vào mã nguồn hoặc cấu hình Next.js.
Next.js chuyển tiếp `/api/v1` tới localhost cổng 8080.

Trong cửa sổ thứ nhất, khởi động dịch vụ Compose `db` dùng `postgres:19.0`.
Gắn volume mới `football_pg19` tại `/var/lib/postgresql`. Khi khởi tạo volume trống,
ảnh tạo `football` theo `POSTGRES_DB` và chạy tệp khởi tạo từ `db/init/` được gắn
vào `/docker-entrypoint-initdb.d` để tạo `football_demo`. Nếu cổng 5432 đang dùng,
đặt `POSTGRES_PORT` trong `.env` để Compose và Spring Boot cùng dùng cổng mới.

```powershell
docker compose -f compose.yaml -f compose.local.yaml up -d --wait db
$dbUser = docker compose exec -T db printenv POSTGRES_USER
docker compose exec -T db psql -U $dbUser -d football -Atc 'SHOW server_version_num'
docker compose exec -T db psql -U $dbUser -d football_demo -Atc 'SELECT current_database()'
```

Kết quả lần lượt phải là số từ `190000` đến `199999` và `football_demo`.
Flyway áp dụng lược đồ khi khởi động dịch vụ Java. Hồ sơ `demo` chỉ nạp bộ mẫu
có nhãn vào `football_demo` và tắt đồng bộ bên ngoài.

```powershell
Set-Location backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,demo"
```

Cửa sổ thứ hai chạy giao diện ở `http://localhost:3000`.

```powershell
Set-Location frontend
npm ci
npm run dev
```

Cửa sổ thứ ba kiểm tra đường dẫn qua Next.js.

```powershell
$api = 'http://localhost:3000/api/v1'
Invoke-RestMethod "$api/leagues"
Invoke-RestMethod "$api/simulations"
Invoke-RestMethod "$api/matches?date=2026-07-02&tz=Asia%2FHo_Chi_Minh"
```

Bộ mẫu phải có hai giải, hai mùa, hai bảng kiểm thử, cầu thủ trùng tên, chuyển
đội, kịch bản `goal-review` và ngày trống 2026-07-02 theo Asia/Ho_Chi_Minh.
Danh sách kịch bản có mode SIMULATION. Trên giao diện demo, ghi “Dữ liệu mẫu”
cho mọi trang dùng bộ mẫu, kể cả các trang mô phỏng luồng tra cứu thông thường.

Kiểm tra FR-001 và FR-002 với dữ liệu mẫu trước khi đo thao tác người dùng.

- Chọn một giải. Thử ngày đầu, ngày cuối, một ngày trước và một ngày sau phạm vi
  lịch đã tính theo múi giờ thiết bị. Hai ngày biên trả 200. Hai ngày ngoài trả
  400 `DATE_OUT_OF_RANGE` cùng khoảng ngày hỗ trợ. Đổi ngày vẫn giữ giải đã chọn.
- Bỏ lọc giải và chọn ngày chỉ thuộc phạm vi của một giải, mong đợi 200.
  Ngày 2026-07-02 trả 200 với danh sách rỗng. Giả lập nguồn chưa có bản công bố,
  mong đợi 503 và nút “Thử lại”.
- Kiểm tra lịch, chi tiết và hồ sơ đội ở DEMO và lặp lại ở REAL khi chạy T066.
  `Match.minute` trả `null`, sự kiện phút 45+2 vẫn hiện đúng trong mẫu. Ở SIMULATION,
  kiểm tra lần lượt phút chưa biết, phút 0 và phút 12.
Xem [hợp đồng HTTP](contracts/api.md) và [hành vi giao diện](contracts/ui.md).

## 2. Kiểm thử tự động

Chạy kiểm thử backend từ gốc repo với Docker hoạt động. Các kiểm thử tích hợp
dùng Testcontainers với cùng ảnh `postgres:19.0` và phản hồi nhà cung cấp cố định.

```powershell
Set-Location backend
.\mvnw.cmd verify
```

Trong bước `verify`, kiểm thử tích hợp phải xác nhận các điều kiện sau.

1. Đọc `server_version_num` qua JDBC và xác nhận phiên bản chính là 19. Chạy
   Flyway trên cơ sở dữ liệu trống và kiểm tra lịch sử migration thành công.
2. Ghi rồi đọc lại một trận qua nửa đêm, một giá trị thống kê 0 và một giá trị
   thiếu. Đối chiếu cùng thời điểm UTC khi đổi múi giờ, phân biệt 0 với `NULL`.
3. Khởi động lại ứng dụng trên cùng cơ sở dữ liệu, chạy Flyway validate, đọc lại
   trận và xác nhận số migration đã áp dụng cùng số bản ghi không tăng.
4. Mô phỏng một lần nhập quá hạn, cho lần kế tiếp tiếp quản rồi thử công bố bản
   cũ. Chỉ thế hệ còn quyền chạy được phép cập nhật dữ liệu.

Dừng máy chủ phát triển Next.js trước khi dựng bản kiểm thử. Giữ backend demo
đang chạy. Playwright tự khởi động `npm run start` trên cổng 3000.

```powershell
Set-Location frontend
npm run test:unit
npm run build
npx playwright install chromium
npm run test:e2e -- --workers=1
```

Kết quả mong đợi gồm kiểm tra định dạng JSON, giao dịch khi lỗi giữa trang,
nhập lại cùng dữ liệu, hai lần nhập chồng nhau, ngày qua nửa đêm, xác nhận trễ,
đính chính, thiếu thống kê và các hành trình 1–4. Kiểm thử tự động dùng đồng hồ giả
cho các mốc dài. Ghi lại kết quả kiểm tra với người dùng riêng.

### Hồi quy chuyển nguồn với dữ liệu cố định

Bổ sung các tình huống sau vào `verify`. Không cần key hoặc mạng Highlightly.

| Đầu vào | Kết quả mong đợi |
|---|---|
| 340 trận, offset 0/100/200/300, trang cuối 40 dòng | Đúng 340 ID sau hai lần nhập. Đảo thứ tự đội trong thống kê không đổi số liệu. |
| Trang giữa lặp ID, tổng đổi, HTTP 200 hạn chế gói, 403 hoặc 429 | Giữ bản cũ, ghi đúng lỗi. Với 429 dừng cả đợt, khởi động lại không cấp thêm lượt. |
| Trận 1319237153 có hai tổng khác nhau, thiếu tổng trực tiếp | Sút trúng đích vẫn có giá trị, tổng thiếu hiển thị “Chưa có dữ liệu”, trận này không đạt FR-007. |
| Cầu thủ 177254, thêm trường hợp trùng tên và chuyển đội | Đúng 35/27 và 16/15 theo mùa như [mẫu](research.md), không cộng hai đội. |
| DB cũ có đội và trận đã lưu, trận hoãn đổi ngày, thêm mục sau chuyển rồi hoàn tác | ID cũ ổn định, một trận chỉ xuất hiện một lần. Mục ngoài phạm vi vẫn bỏ lưu được. Tài khoản khác không thấy dữ liệu riêng. |
| Chạy Demo và Free sau Real | Không gọi Highlightly, không xuất hiện đội hoặc trận trùng giữa các chế độ. |

## 3. Đối chiếu nguồn thật

Dùng bản sao cơ sở dữ liệu `football` cho cả `coverage` và `real`. Dùng khóa Highlightly của backend.
Dừng backend demo. Cấp khóa bí mật qua môi trường
của tiến trình hoặc tệp local. Hồ sơ `coverage` chạy một lần, không mở máy chủ web,
sau đó thoát. Từ gốc repo chạy khối [kiểm tra báo cáo](#kiểm-tra-báo-cáo-cho-docker-và-local)
trước, rồi chạy cả khối bên dưới trong cùng cửa sổ.

```powershell
Set-Location backend
# Dùng JAR đã dựng ở bước verify.
$coverageId = [guid]::NewGuid().ToString()
$started = [DateTimeOffset]::UtcNow
java -jar target/football-0.0.1-SNAPSHOT.jar --spring.profiles.active=local,coverage "--football.coverage.run-id=$coverageId"
Assert-HighlightlyCoverage 'target/coverage-report.json' $LASTEXITCODE $coverageId $started
if (!$?) { throw 'Coverage failed' }
# Chỉ chạy sau khi đã đối chiếu T165–T168. Giữ batchId để hoàn tác.
$batchId = (Get-Content target/coverage-report.json -Raw | ConvertFrom-Json).batchId
java -jar target/football-0.0.1-SNAPSHOT.jar --spring.profiles.active=local,real --spring.main.web-application-type=none "--football.coverage.run-id=$coverageId" --football.ingestion.enabled=false --football.switch.action=activate
if ($LASTEXITCODE) { throw 'Activation failed' }
java -jar target/football-0.0.1-SNAPSHOT.jar --spring.profiles.active=local,real "--football.coverage.run-id=$coverageId" --football.ingestion.enabled=true
```

Với cả hai cách, thử báo cáo cũ, UUID khác, cặp trùng, thiếu roster, bằng chứng
hết hạn và mã thoát khác 0. Mỗi ca phải dừng trước khi bật đồng bộ. Backend
xác minh lại theo [hợp đồng](contracts/highlightly.md) kể cả khi chạy trực tiếp.

Chờ nhập xong các phạm vi cần kiểm tra. Mở lại Next.js, chọn cả hai mùa
của từng giải, so sánh giao diện với báo cáo và dữ liệu nguồn. Ngắt đồng bộ
giữa hai trang và cho chạy lại. Phải tiếp tục đọc được bản công bố hoàn chỉnh
và không phát sinh bản sao.

## 4. Nghiệm thu đầu cuối

### T032 và T065 — Kiểm tra bằng dữ liệu mẫu

Ở T032, dùng hồ sơ `demo` để so sánh lịch và kết quả mẫu trước và sau khi chạy
mô phỏng. Chạy các trường hợp US1 của SC-001 đến SC-003 trên dữ liệu mẫu.
T065 chạy lại
toàn bộ kiểm thử sau khi hoàn thành US1–US4. Hai bước này chạy được khi chưa có khóa API.

| Mã | Tình huống cố định và kết quả mong đợi |
|---|---|
| SC-001 | Tra lịch hai giải, kiểm tra trận 23:50, hoãn, đổi ngày và các trường hợp biên ở mục 1. |
| SC-002 | Mở mô phỏng từ ngày trống, chạy và chạy lại. Hai lần có cùng trạng thái đầu, thứ tự sự kiện và nhãn. Sau bản 7 báo 1–0, bản 8 hủy bàn, gửi lại bản 7 và 8. Tỷ số vẫn là 0–0. Bỏ phản hồi từ lần chạy trước. |
| SC-003 | Ngắt mạng và kiểm tra cảnh báo ngay. Khi mạng hoạt động nhưng chỉ nhận bản trùng, ở giây 120 chưa báo trễ, giây 121 phải báo. Bản mới hợp lệ xóa cảnh báo. |
| SC-004 | So sánh 6 và 3 cú sút trúng đích, 0 thẻ đỏ và chỉ số kiểm soát bóng bị thiếu. |
| SC-005 | Kiểm tra bằng điểm, trừ điểm và chuyển bảng bằng mẫu. Quay lại từ đội hoặc trận phải khôi phục vị trí nếu trận còn trong bộ lọc. |
| SC-006 | Tìm cầu thủ trùng tên, đổi đội từ 3 bàn sang 2 bàn. Đối chiếu phong độ năm trận kể cả sân khách và luân lưu. |

Với SC-002, phát lại cùng chuỗi 20 cập nhật hợp lệ trên danh sách và trên chi tiết
trong hai lượt chạy. Ghép các lần đo theo `revision`. Mỗi lượt ghi thời điểm nhận
từng bản hợp lệ và thời điểm giao diện hiển thị đúng bản đó. Cả 20/20 bản trên
từng màn hình phải có độ trễ tối đa 30 giây mỗi bản. Thiếu một lần đo hoặc có
một bản vượt ngưỡng đều là lỗi. Đo riêng các tình huống trùng và sai thứ tự.

### T066 — Đối chiếu với nguồn thật

Sau T062 và T065, dùng hồ sơ `real` theo mục 3. Đối chiếu cả 10 cặp giải và mùa
với nguồn và báo cáo độ phủ. Ghi mã đối tượng, thời điểm và kết quả từng cặp.

| Mã | Bằng chứng từ dữ liệu thật |
|---|---|
| SC-001 | Tra được lịch và khớp ít nhất một kết quả đã công bố cho mỗi cặp. |
| SC-002 | Đối chiếu lịch và kết quả với nguồn trước và sau khi chạy mô phỏng. Kiểm tra cả ngày mở mô phỏng và trận đã có kết quả. Mọi thay đổi phải truy được về nguồn thật. |
| SC-004 | Đối chiếu diễn biến, hai số sút trúng đích và tổng sút nếu có của cả hai đội trên cùng một trận đã kết thúc cho mỗi cặp. |
| SC-005 | Chuyển mùa ở cả năm giải và đối chiếu thứ tự, điểm với từng bảng chính thức. |
| SC-006 | Đối chiếu số lần ra sân và số bàn của ít nhất một cầu thủ đúng đội cho mỗi cặp. |

### T067 — Đo với người dùng và tổng hợp

Dùng cùng bộ mẫu cố định cho 10 người. SC-001 cần ít nhất 9 người tìm đúng giờ
hoặc kết quả trong 30 giây từ lúc mở lịch, không cần trợ giúp. SC-004 cần ít nhất
8 người so sánh đúng hai đội và phân biệt số 0 với dữ liệu thiếu trong một phút.
SC-006 cần ít nhất 8 người tìm đúng cầu thủ, đọc đúng số bàn theo đội và số trận
thắng gần đây trong hai phút.

Trong `acceptance.md`, ghi riêng kết quả tự động, kết quả đối chiếu thật và
số người đạt cùng thời gian. Dùng [phiếu đo và bảng kết quả](acceptance.md).
Mỗi tiêu chí chỉ đạt khi đủ các phần tương ứng.
Khi thiếu quyền nguồn, ghi phần đối chiếu thật là chưa kiểm chứng.
