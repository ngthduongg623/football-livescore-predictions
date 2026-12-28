# Hướng dẫn kiểm chứng sau khi triển khai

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
`API_FOOTBALL_KEY` ở backend khi dùng dữ liệu thật. Hồ sơ local đọc được khóa
trong tệp `.env` ở gốc. Không đưa khóa vào mã nguồn hoặc cấu hình Next.js.
Next.js chuyển tiếp `/api/v1` tới localhost cổng 8080.

Trong cửa sổ thứ nhất, khởi động dịch vụ Compose `db` dùng `postgres:19.0`.
Gắn volume mới `football_pg19` tại `/var/lib/postgresql`. Khi khởi tạo volume trống,
ảnh tạo `football` theo `POSTGRES_DB` và chạy tệp khởi tạo từ `db/init/` được gắn
vào `/docker-entrypoint-initdb.d` để tạo `football_demo`. Nếu cổng 5432 đang dùng,
đặt `POSTGRES_PORT` trong `.env` để Compose và Spring Boot cùng dùng cổng mới.

```powershell
docker compose up -d --wait db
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

## 3. Đối chiếu nguồn thật

Dùng cơ sở dữ liệu `football` cho cả `coverage` và `real`. Tài khoản cần quyền
đọc các mùa mục tiêu và toàn bộ trang cầu thủ theo [giới hạn nguồn](research.md#quyền-truy-cập-cho-hai-mùa).
Dừng backend demo. Cấp khóa bí mật qua môi trường
của tiến trình hoặc tệp local. Hồ sơ `coverage` chạy một lần, không mở máy chủ web,
sau đó thoát. Từ gốc repo chạy trong cửa sổ PowerShell mới.

```powershell
Set-Location backend
# Dùng JAR đã dựng ở bước verify.
java -jar target/football-0.0.1-SNAPSHOT.jar --spring.profiles.active=local,coverage
$coverageExit = $LASTEXITCODE
$report = Get-Content target/coverage-report.json -Raw | ConvertFrom-Json
$report.rows | Select-Object league,season,period,checkedAt,error
```

Kiểm tra `backend/target/coverage-report.json` theo [quy tắc 10 cặp](research.md).
Thiếu khóa, thiếu quyền, hết hạn mức hoặc thiếu bất cứ cặp nào phải trả mã thoát
khác 0 với nguyên nhân. Dùng bảng ở mục 4 để xác định bằng chứng cần thu cho từng chế độ.
Nếu có `PLAN_RESTRICTION`, kiểm tra quyền mùa giải của gói API-Football.
Các bước sau điểm dừng của từng cặp vẫn chưa được xác minh.
Kiểm tra cả kết quả đọc trang cuối của danh sách cầu thủ. Sau khi đạt 10/10 cặp
và có quyền truy cập đủ trang, chạy đồng bộ thật trong cùng cửa sổ.

```powershell
if ($coverageExit -eq 0 -and $report.passed -and $report.rows.Count -eq 10) {
    java -jar target/football-0.0.1-SNAPSHOT.jar --spring.profiles.active=local,real
}
```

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
| SC-004 | Đối chiếu diễn biến và bốn số về cú sút của cả hai đội trên cùng một trận đã kết thúc cho mỗi cặp. |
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
