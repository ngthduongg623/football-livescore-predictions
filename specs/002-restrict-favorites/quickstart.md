# Chạy và kiểm chứng 002

Phase 4 bổ sung lưu đội và trận theo tài khoản đã đăng nhập. Chạy từ gốc
repository bằng PowerShell. Cần Docker Compose v2, JDK 21, Node 24 theo engines,
Chromium của Playwright và Docker cho Testcontainers. Dùng máy thử riêng nếu cổng
3000 đã bận. Không dừng stack đang dùng, không dùng down -v.

## Cô lập trước khi chạy

Dùng lớp cuối compose.test.yaml với project fav002test như lệnh bên dưới.
Volume DB thử là fav002test_pg19. Từng mode có volume khóa riêng, Mailpit
chạy nội bộ và chỉ mở UI ở loopback. Chỉ dùng bản sao kho Free gắn chỉ đọc, chuyển /reports sang thư mục thử riêng. Không chạy download.
Dùng project riêng và kiểm tra tên volume thực tế vì tên đặt cố định không đổi
theo project. Không ghi cấu hình đã nội suy hoặc secrets vào log.
Trước mỗi lần up trên máy thử nội bộ, kiểm tra mô hình Compose đã ghép bằng scripts/test-compose-auth.ps1.
Dừng nếu có volume dùng chung với hệ thống đang dùng, đường dẫn ghi vào kho gốc hoặc thiếu lớp test.
Với DB trắng và bản sao V9, dùng hai volume thử khác nhau. Đối chiếu số dòng,
ID, nguồn, mốc dữ liệu và hash tệp kho trước và sau. Không nâng cấp DB gốc.

## Development

Tạo .env từ .env.example nếu chưa có, đặt POSTGRES_PASSWORD riêng. Giữ .env,
khóa và thư ngoài Git và build context. Compose mặc định cần tự tạo khóa thử,
PUBLIC_ORIGIN=http://localhost:3000, SMTP mailpit:1025. Không cần khóa API cho Demo.
Cần Compose hỗ trợ !reset và !override. Chạy từng lệnh và dừng nếu kiểm tra thất bại. Không bật profile tools.

```powershell
$demo = @('-p','fav002test','-f','compose.yaml','-f','compose.test.yaml')
.\scripts\test-compose-auth.ps1 -Mode demo -IsolationOnly
docker compose @demo config --quiet
docker compose @demo up -d --build --wait
docker compose @demo ps
Invoke-RestMethod http://localhost:3000/api/v1/health
.\scripts\test-compose-auth.ps1 -Mode demo -Runtime
.\scripts\test-public-routes.ps1
```

Tùy chọn -Runtime chạy lại keygen, khởi động lại backend thử và kiểm tra quyền đọc,
khóa không đổi, log và lịch sử image. Keygen thoát mã 0 sau khi tạo hoặc kiểm tra
khóa. JWT_PRIVATE_KEY_PATH và JWT_PUBLIC_KEY_PATH chỉ chứa đường dẫn tệp.
Không dùng khóa development ngoài máy thử.

Sau Phase 2, GET /api/v1/auth/csrf trả token trong data và cookie đối chiếu.
Không chép các giá trị này vào log. GET /api/v1/favorites khi chưa đăng nhập
trả 401. Các tuyến ngoài danh sách vẫn bị chặn. Nếu chạy backend web ngoài
Docker, đặt JWT_PRIVATE_KEY_PATH và JWT_PUBLIC_KEY_PATH trỏ tới cặp RSA PEM
PKCS#8 và X.509 riêng, bên ngoài repo. Không dùng khóa của môi trường khác.
Coverage không cần khóa. Các IT tự tạo khóa tạm.

Mở [ứng dụng](http://localhost:3000) và [Mailpit](http://localhost:8025).
Kiểm tra mode DEMO, status UP, Mailpit chỉ công bố 8025 trên loopback. Kiểm tra
lại trên DB mới và bản sao V9 đã có dữ liệu. V10 phải giữ nguyên trận và đội.
Khởi động lại backend, kiểm tra các lựa chọn vẫn còn sau đăng nhập lại.

## Dùng thử tài khoản trên Demo

1. Tại lịch, nhấn Yêu thích hoặc Đăng nhập, chọn Đăng ký. Nhập địa chỉ thử
   riêng trên miền example.test. Không dùng mật khẩu thật.
2. Mở Mailpit trên máy thử, tìm thư theo địa chỉ vừa nhập, mở liên kết trong
   cửa sổ khác. Nhập mật khẩu dài 15–128 ký tự và bấm Xác nhận. Chỉ mở thư
   chưa kích hoạt tài khoản. Trở lại lịch, đăng nhập rồi tải lại trang.
3. Đăng xuất, mở Quên mật khẩu. Đợi ít nhất 60 giây từ lần gửi thư trước
   rồi yêu cầu thư mới. Hoàn tất đặt lại, đăng nhập bằng mật khẩu mới.
   Thư chỉ đến Mailpit, không đến hộp thư Internet. Không chia sẻ liên kết hoặc log.
4. Chạy E2E như bên dưới. Ca account.spec.js chờ đủ khoảng cách giữa hai thư.
   Các yêu cầu gửi quá hạn mức email vẫn nhận phản hồi chung. Trong Compose thử,
   Next.js ghi đè X-Football-Client-IP bằng địa chỉ kết nối. Spring chỉ nhận
   địa chỉ này từ dịch vụ frontend. Khách qua cùng NAT vẫn có thể chung hạn mức.
   Trên Demo cô lập chạy `node scripts/test-auth-proxy.js` để kiểm tra hai IP
   và các header tự khai. Mỗi IP cần còn ít nhất hai lượt cho từng hạn mức.

## Kiểm tra bổ sung Phase 8

- Chạy `node --test scripts/auth-proxy.test.js backend/free.test.mjs` từ gốc.
  Trên Demo cô lập, chạy riêng `node scripts/test-auth-proxy.js` khi không có
  lượt đăng nhập hoặc gửi thư khác. Script chỉ so sánh bộ đếm trong bộ nhớ.
- Playwright kiểm tra phản hồi đăng xuất tab A đến sau khi đăng nhập B.
  Sau đăng xuất, cookie chọn phiên có thể còn tới khi hết hạn. Kiểm tra
  JWT tương ứng đã bị xóa và không truy cập được dữ liệu khi chỉ có bộ chọn.
- Khi danh sách tổng và lịch theo ngày khác tập ID, giao diện đọc lại một lần.
  Nếu vẫn khác, các nút lưu bị khóa cho tới khi người dùng thử lại thành công.
- Ca đăng ký trùng dùng email riêng đã xác minh, đợi 61 giây sau yêu cầu
  gửi thư đầu tiên để bảo đảm còn hạn mức và kiểm tra lại mật khẩu cũ.

## Kịch bản nghiệm thu

Dùng hai ngữ cảnh trình duyệt độc lập, hai email thử A và B trên miền example.test,
đội X và trận M có X tham gia ngày D lấy từ cùng lịch Demo. Dùng đồng hồ cố định
trong kiểm thử tự động. Xem [hợp đồng](contracts/api.md) và [giao dịch](data-model.md).

1. Khách mở lịch đã lọc, chi tiết, hồ sơ đội, thử lưu, bỏ lưu và xem dấu của đội
   và trận. Cả 6 lần không thay đổi hoặc lộ dữ liệu. Hủy lời mời và kiểm tra ngữ cảnh.
2. Đăng ký bằng email A, thử trùng, kiểm tra đăng nhập khi chưa xác minh.
   Mở thư ngoài dự kiến không tạo mật khẩu. Xin lại trên thiết bị khác, chỉ lúc
   chủ động xác minh mới đặt mật khẩu. Thử sai mật khẩu, hết hạn chờ 48 giờ
   và đăng ký lại. Gửi lại, mở thư trong Mailpit,
   kiểm tra mã cũ, hết hạn, sai mục đích, dùng lại và hai lần xác nhận đồng thời.
   Chỉ một lần hợp lệ. Dừng Mailpit trong môi trường thử, kiểm tra không mất đăng ký
   hoặc mã cũ còn hạn. Bật lại và kiểm tra gửi lại. Dùng đồng hồ thử và SMTP giả lập trong IT
   để đảo thứ tự hai worker, hết lease và dừng sau SMTP trước commit. Chỉ mã
   được kích hoạt hợp lệ cuối cùng dùng được, gửi lỗi không hủy mã cũ còn hạn. Đăng nhập, không tự lưu.
3. Mở ngày không có trận và kiểm tra đội trùng tên, ngữ cảnh giải và mùa,
   bỏ lưu mục không còn khả dụng. Lỗi tạm thời không được xóa mục. Đặt lại dữ liệu thử.
   Lưu X và M. Ngày D có một M. Bỏ M còn trận qua X, bỏ X thì trống. Thử riêng M.
   Đổi ngày thi đấu qua dữ liệu thử, kiểm tra hai múi giờ. Từ chi tiết quay lại đúng vị trí.
4. Cùng A trên hai thiết bị, thử lần lượt thêm và bỏ mỗi loại theo hai chiều,
   8/8 đúng sau đăng nhập, mở hoặc tải lại. Sửa khác mục giữ cả hai, cùng mục
   lấy commit cuối. Mất mạng trước gửi không tự ghi khi mạng trở lại.
5. Đăng xuất một thiết bị, phiên kia còn hợp lệ. Thực hiện 10 vòng A → khách → B → A
   trên máy dùng chung, kiểm tra Back, tab cũ, phản hồi về muộn và tài khoản hết hạn.
   Không được thấy hoặc sửa lựa chọn của nhau. Đặt lại mật khẩu A qua Mailpit,
   cả hai phiên cũ và mật khẩu cũ bị từ chối. Đăng nhập mới thấy nguyên danh sách.
   Đo thu hồi từ xa trên lịch, hồ sơ đội, chi tiết và mục yêu thích. Ngay sau
   commit yêu cầu riêng phải bị chặn, mọi dấu riêng bị che trong 30 giây kể cả
   khi phản hồi bị treo. Kiểm tra ẩn ngay khi đổi người, mất mạng hoặc hết hạn.
6. Qua cổng 3000 kiểm tra Set-Cookie, no-store, CSRF, giới hạn gửi, Origin sai,
   token sai chữ ký, sai môi trường, hết hạn và thu hồi bằng dữ liệu thử. Không có
   bí mật trong log ứng dụng, ảnh build, lịch sử hay bộ nhớ lưu trữ của trình duyệt.
   Chỉ lưu bằng chứng đã che thông tin, không đính kèm thư, cookie hoặc trace thô.
7. Đo tải theo [plan](plan.md). Với SC-004, cấp tài khoản đã xác minh cho 10 người,
   đo từ lần chọn lưu đầu tới khi lưu đúng mục, ghi kết quả ẩn danh từng người.
   Nghiệm thu riêng với ngưỡng 9/10 trong 60 giây. Không dùng thay T121.

## Thứ tự kiểm thử

T001 đo trước khi thêm dependency. T002–T006 giữ các GET công khai, health và
Docker Demo xanh. T008–T010 và mọi IT bảo mật dùng bộ lọc Spring thật. T036 chỉ
kiểm tra tài khoản qua Shell, T050 kiểm tra phần lưu của US1 và US2, T060 hoàn tất
thu hồi nhiều thiết bị. Chạy các ca có nút lưu từ Phase 4 trở đi.

## Thử yêu thích trên Demo

Mở [lịch mẫu](http://localhost:3000/?date=2026-12-28) với múi giờ Asia/Ho_Chi_Minh.
Chọn **Lưu trận**, đăng nhập và chọn lại nút để xác nhận. Mở hồ sơ đội cùng trận,
chọn **Lưu đội**, sau đó mở [Yêu thích](http://localhost:3000/favorites?date=2026-12-28).
Trận xuất hiện một lần trong lịch ngày và có mặt trong danh sách lưu riêng.
Bỏ lưu riêng vẫn thấy trận qua đội. Khi bỏ cả đội, lịch yêu thích trống.
Mở ngày 02/07/2026 để kiểm tra mục lưu ngoài ngày. Dùng hai hồ sơ trình duyệt
độc lập đăng nhập cùng tài khoản, mở lại trang sau mỗi thay đổi.
Nếu mất phản hồi khi ghi, dùng **Tải lại yêu thích** để đối chiếu trước khi chọn lại.

Sau khi stack Demo thử đã Healthy, chạy riêng kiểm thử qua Next.js từ frontend
với E2E_DOCKER=1 bằng `npm run test:e2e -- favorites.spec.js --workers=1`.
Ca này tạo tài khoản thử và nhận thư qua Mailpit.

## Kiểm tra phiên trên Demo sau Phase 5

Khi stack thử đã Healthy, chạy trong frontend với E2E_DOCKER=1 bằng
`npm run test:e2e -- privacy.spec.js --workers=1`. Ca khôi phục đợi đủ
60 giây giữa hai lần xin thư, sau đó giữ phản hồi kiểm tra phiên của trang
yêu thích. Đọc dòng SC-003 theo thứ tự lịch, đội, chi tiết, yêu thích.
Mỗi thời gian tính bằng mili giây phải nằm trong khoảng 0–30000.

Khi đổi tab hoặc trở lại từ lịch sử, giao diện ẩn lựa chọn đến khi xác nhận
được phiên. Khi mất mạng, dữ liệu riêng bị che. Khi có mạng lại, kiểm tra lại
phiên và đọc lựa chọn, không gửi lại thao tác cũ. Trong lúc trang đang hiện,
chỉ kiểm tra phiên mỗi 20 giây. Đăng xuất một thiết bị vẫn giữ phiên thiết bị
khác. Đặt lại mật khẩu thu hồi toàn bộ phiên của cùng tài khoản.

Backend kiểm tra dọn dữ liệu sau một phút khởi động và mỗi giờ sau đó.
Phiên và mã mất hiệu lực được giữ 24 giờ. Với việc thư đã kết thúc,
next_try_at ghi thời điểm kết thúc. Sau 24 giờ chỉ xóa việc khi đã dọn hết
mã tham chiếu. Đăng ký chưa xác minh đến hạn 48 giờ được dọn cùng mã và việc
liên quan. Tác vụ bỏ qua tài khoản đang bị khóa để xử lý ở lượt sau.

## Hồi quy tự động trên Demo

```powershell
Push-Location backend
.\mvnw.cmd verify
node --test free.test.mjs
Pop-Location
Push-Location frontend
npm ci
npx playwright install chromium
npm run test:unit
npm run build
$env:E2E_DOCKER='1'
npm run test:e2e -- --workers=1
Remove-Item Env:E2E_DOCKER
Pop-Location
```

Dừng khi có lệnh lỗi. Đối chiếu từng ca cũ với mốc Phase 16 gồm 52 unit backend,
10 tích hợp, 11 Vitest, 32 Playwright và 2 Node. Không chỉ so tổng 107. Ghi riêng
ca mới, lỗi, ca bỏ qua, thời gian, phiên bản và mode. Kiểm tra coverage chạy không
cần khóa JWT hoặc SMTP khi không có web. T120 và T121 của 001 giữ mở.

## Kiểm tra các chế độ và triển khai

Chạy lần lượt, không đồng thời. Lớp test bỏ secret nhà cung cấp và tắt đồng bộ Real.
Trước khi chạy Free, sao chép các tệp JSON đã xác nhận vào
backend/target/fav002test/archive, đối chiếu hash với kho gốc theo [001](../001-track-football/quickstart.md).

```powershell
.\scripts\test-compose-auth.ps1 -Mode real -IsolationOnly
docker compose -p fav002test -f compose.yaml -f compose.real.yaml -f compose.test.yaml up -d --build --wait
Invoke-RestMethod http://localhost:3000/api/v1/health
.\scripts\test-compose-auth.ps1 -Mode real -Runtime
.\scripts\test-compose-auth.ps1 -Mode free -IsolationOnly
docker compose -p fav002test -f compose.yaml -f compose.free.yaml -f compose.test.yaml up -d --build --wait
Invoke-RestMethod http://localhost:3000/api/v1/health
.\scripts\test-compose-auth.ps1 -Mode free -Runtime
Push-Location frontend
node tests/free-smoke.mjs
Pop-Location
```

Kiểm tra Real khi thiếu publication còn health UP, tuyến nghiệp vụ trả 503 và
nút thử lại hoạt động. Free giữ đủ 5 giải, hai mùa lịch sử và ghi rõ phần thiếu.
Cookie Demo không mở được Free hoặc Real. Lặp thao tác yêu thích với kho Free,
đối chiếu không phát sinh lượt gọi nhà cung cấp.

## Kiểm tra tự động Phase 6

Từ gốc repo trên PowerShell, đặt JAVA_HOME trỏ tới JDK 21. Dùng Compose v2 có
!override và !reset. Lệnh ProductionChecks chỉ dựng mô hình cấu hình bằng biến
thử và chạy Testcontainers. Không khởi động production hoặc gửi thư ra ngoài.

```powershell
.\scripts\test-compose-auth.ps1 -ProductionChecks
```

Bắt đầu tại Demo thử đã build từ mã hiện tại, sau khi hoàn tất Playwright.
Các lệnh sau thay cho thao tác chuyển mode thủ công ở trên. Chỉ dùng bản sao
Free đủ tệp. Đóng các tác vụ khác đang truy cập stack này.

```powershell
node frontend/tests/modes-smoke.mjs
if ($LASTEXITCODE) { throw 'Mode smoke failed' }
node frontend/tests/free-smoke.mjs
if ($LASTEXITCODE) { throw 'Free UI failed' }
.\scripts\test-compose-auth.ps1 -Mode free -Audit
node scripts/test-favorites-load.js
if ($LASTEXITCODE) { throw 'Review load results' }
```

modes-smoke kiểm tra SHA-256 hai thư mục, phiên Demo, Real trống, Free,
khởi động lại và hai ngữ cảnh Chromium. Script chỉ đổi stack fav002test và
để Free chạy. Coverage không mở web, cố ý không cấp khóa Real. Báo cáo Real
phải có 10 MISSING_KEY. Free dùng 10 cặp lịch sử, nên passed=false và mã
thoát 1 là dự kiến. Đọc từng lý do trong free-coverage.json. Không lấy các
báo cáo này thay cho T120. Audit kiểm tra dấu hiệu bí mật trong log, lịch sử
image, tên tệp trong /app và việc không tạo tệp trace trình duyệt.

Bài tải tạo 100 tài khoản riêng có hậu tố example.test trong schema free_archive
của volume thử. Dùng cùng mật khẩu ngẫu nhiên chỉ cho lượt đo, băm qua ứng dụng.
Mỗi tài khoản có 20 đội và 100 trận. Sau 15 giây làm nóng, chạy 20 luồng luân
phiên tài khoản trong 300 giây. Đo cả lấy CSRF khi ghi. Mã 1 báo lỗi kiểm tra,
mã 2 báo có tuyến đạt hoặc vượt 500 ms ở p95. Các bản ghi chỉ tồn tại trong DB
thử, không sử dụng người dùng thật.

## Cấp quyền PostgreSQL trên bản sao

1. Dùng cluster riêng. Sao lưu DB và kiểm tra khôi phục sang volume khác trước
   khi thay đổi quyền. So khớp ID đội, trận, publication và số dòng theo schema.
   Không chạy trên football_pg19. Với volume mới cần khởi tạo DB football trước,
   vì lớp production chỉ nhận volume có sẵn.
2. Dùng psql với quyền quản trị và bật ON_ERROR_STOP. Chọn duy nhất public
   cho Real hoặc free_archive cho Free. Tạo schema đích nếu chưa tồn tại.
   Thư mục production lồng trong db/init không tự chạy khi DB khởi tạo.
   Ví dụ dưới đây dùng Real và chạy psql từ gốc repo.

```sql
SET search_path TO public;
\i db/init/production/roles.sql
\password football_public_flyway
\password football_public_web
```

3. Với Free dùng football_free_archive_flyway và football_free_archive_web.
   Dùng mật khẩu riêng, đưa vào kho bí mật qua kênh kín. Script chuyển quyền
   sở hữu các đối tượng đã biết sang Flyway. Sau mỗi migrate, afterMigrate.sql
   cấp quyền ứng dụng trên các bảng nghiệp vụ, không cấp DDL hoặc ghi lịch sử
   Flyway. V10 thêm tài khoản và lựa chọn, V11 thêm thời điểm xếp hàng thư.
   Free cần ghi các bảng nhập kho khi khởi động. Real mặc định chỉ đọc bóng đá.
   Nếu dùng đồng bộ Real trong cùng tiến trình, chạy
   `db/init/production/enable-real-import.sql` bằng quản trị sau migrate rồi mới
   bật REAL_SYNC_ENABLED. Chỉ cấp quyền này cho nơi được phép gọi nhà cung cấp.
4. Chạy lại ProductionChecks trên bản build định dùng. RoleMigrationIT tạo hai
   bản sao PostgreSQL V9 có giải, đội và trận trong Testcontainers, nâng cấp
   bằng vai trò Flyway và thử các quyền được cấp lẫn bị từ chối qua vai trò web.
   Kiểm tra riêng dữ liệu thực tế đã phục hồi ở staging.

## Production và staging

Production dùng lớp compose.production.yaml sau lớp dữ liệu, HTTPS qua proxy tin cậy
tới cổng 3000, PUBLIC_ORIGIN đúng miền, SES SMTP theo [nghiên cứu](research.md).
Gắn secrets từ kho bí mật của máy chủ cho JWT_PRIVATE_KEY, JWT_PUBLIC_KEY,
SMTP_USERNAME, SMTP_PASSWORD và mật khẩu DB. Không công bố DB, SMTP, backend hoặc
Mailpit. Chỉ chạy khối sau trên staging riêng đã được cấp quyền, với volume DB
độc lập đã kiểm tra trước. Không chạy trên máy đang giữ dữ liệu Free.

- Đặt PRODUCTION_DB_VOLUME là tên volume ngoài đã chuẩn bị. Không dùng volume
  của Demo, kho Free gốc hoặc môi trường thử. Compose cơ sở cần biến POSTGRES_PASSWORD
  khi nội suy. Dùng giá trị giữ chỗ khác rỗng trong môi trường dựng cấu hình
  production, lớp cuối không đưa mật khẩu quản trị này cho web. Dùng bộ biến
  tách biệt, không bật profile tools hoặc disabled-development.
- PUBLIC_HOST là tên máy chủ chữ thường, PUBLIC_ORIGIN đúng https:// theo tên
  này, không có đường dẫn, cổng hay dấu gạch chéo cuối. Chỉ cho proxy tin cậy
  trên máy chủ truy cập 127.0.0.1:3000. Không ghi cookie, nội dung thư, tham số
  xác minh hay mật khẩu vào log hoặc trace.
- Khi có proxy HTTPS, chỉ cấu hình TRUSTED_INGRESS_IP bằng đúng IP kết nối
  của proxy mà Next.js nhìn thấy sau khi đã cô lập cổng và bảo đảm proxy
  ghi đè X-Real-IP bằng IP khách. Không dùng địa chỉ NAT chung nếu có nguồn
  khác truy cập được qua đó. Nếu để trống, Next.js bỏ qua X-Real-IP và áp
  hạn mức theo IP kết nối. Kiểm chứng từ hai IP thực tại staging trước phát hành.
- AUTH_SECRET_DIR trỏ ngoài repo tới JWT_PRIVATE_KEY, JWT_PUBLIC_KEY, WEB_PASSWORD,
  FLYWAY_PASSWORD, SMTP_USERNAME và SMTP_PASSWORD. Dùng RSA PKCS#8 và X.509 PEM
  riêng theo môi trường. Bảo đảm UID 10001 đọc được tệp mount và không sửa được.
  Với Real, cấp thêm API_FOOTBALL_KEY qua nguồn secret của compose.real.yaml.
- Đặt SES_REGION và SES_FROM. Xác minh miền gửi tại đúng vùng, công bố bản ghi
  [DKIM](https://docs.aws.amazon.com/ses/latest/dg/send-email-authentication-dkim.html)
  do SES cấp. Nếu dùng [MAIL FROM riêng](https://docs.aws.amazon.com/ses/latest/dg/mail-from.html),
  đặt MX và SPF theo SES. Cấu hình TXT _dmarc và kiểm tra miền From khớp DKIM
  hoặc SPF theo [DMARC](https://docs.aws.amazon.com/ses/latest/dg/send-email-authentication-dmarc.html).
  Dùng [thông tin SMTP](https://docs.aws.amazon.com/ses/latest/dg/send-email-smtp.html)
  đúng vùng, chỉ cấp quyền gửi cần thiết. Bắt buộc STARTTLS cổng 587 và kiểm tra
  tên máy chủ. Trong sandbox chỉ dùng địa chỉ đã xác minh được phép. Kiểm tra
  [quyền production](https://docs.aws.amazon.com/ses/latest/dg/request-production-access.html)
  trước khi mở rộng phạm vi. Theo dõi smtp_failure, login_limited và mail_queue
  theo pending, oldest_seconds trong log backend.
- Đổi khóa theo kế hoạch bằng cách thay cặp khóa, đặt khóa công khai cũ vào
  JWT_PREVIOUS_PUBLIC và thêm `-f compose.rotation.yaml` cuối lệnh. Chỉ dùng
  lớp này trong thời gian chuyển tiếp tối đa 30 phút từ lúc ngừng ký bằng khóa cũ.
  Bỏ lớp chuyển tiếp, tạo lại backend và kiểm tra token cũ bị từ chối. Nếu
  khóa lộ, bỏ ngay khóa cũ và thu hồi các phiên liên quan, không chờ chuyển tiếp.

```powershell
docker compose -f compose.yaml -f compose.real.yaml -f compose.production.yaml config --quiet
docker compose -f compose.yaml -f compose.real.yaml -f compose.production.yaml config --services
docker compose -f compose.yaml -f compose.real.yaml -f compose.production.yaml up -d --build --wait
```

Xác nhận không chạy Mailpit hoặc bộ sinh khóa thử, cookie Secure, email tới hộp thư
thử, liên kết đúng miền, không có đường hạ cấp khi thiếu secrets. Nếu lỗi, chặn
tuyến riêng tại proxy, quay lại ảnh ứng dụng đã kiểm chứng tương thích schema
hoặc phục hồi bản sao vào môi trường tách biệt để đối soát. Không hạ migration
hay xóa volume đang dùng. Xác nhận lại health và P1–P2 trước mở lưu lượng.
