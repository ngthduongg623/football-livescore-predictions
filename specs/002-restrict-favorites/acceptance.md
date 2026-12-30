# Bằng chứng kiểm tra 002

## Phase 1 — T001–T006

Project Docker fav002test, volume fav002test_pg19, không dùng football_pg19.
Demo cuối lượt có db, backend, frontend và mailpit healthy. Keygen chạy một lần
và thoát thành công. Xem lệnh chạy tại [quickstart](quickstart.md).

| Bộ thử | Trước thay đổi | Sau thay đổi |
|---|---|---|
| Maven verify, unit | 52/52 | 52/52 |
| Maven verify, Testcontainers | 10/10 | 10/10 |
| node --test backend/free.test.mjs | 2/2 | 2/2 |
| npm run test:unit | 11/11 | 11/11 |
| E2E_DOCKER=1, npm run test:e2e | 32/32 với một worker | 32/32 tuần tự và 32/32 song song sau sửa ca thử |

Lượt song song ban đầu trước và sau Security có 31/32. Ca list latency nhận
revision 1 thay vì 2. Đã giới hạn phản hồi theo runId và elapsedSeconds trong
simulation.spec.js, giữ kiểm tra revision, tỷ số và độ trễ. Lượt cuối 32/32
trong 12,9 giây. Nhật ký cục bộ trong backend/target gồm mvBefore.log,
mvAfter.log, baseSerial.log, e2eAfter.log và finalPhase1.log.

- T001 kiểm tra đỏ khi thiếu lớp test, sau đó xác nhận cô lập cho ba mode.
- T002 trước thay đổi GET favorites trả 404 thay vì 403. Sau thay đổi
  scripts/test-public-routes.ps1 qua Next.js đạt 10 GET công khai và 3 ca từ chối.
- T003–T005 kiểm tra đỏ khi thiếu Mailpit, sau đó kiểm tra loopback, SMTP 1025,
  UID 10001 đọc khóa trên mount chỉ đọc. Đối chiếu 20 tệp cấu hình, mã và log
  không thấy giá trị bí mật đã kiểm tra. Không lưu khóa trong báo cáo.
- T006 chạy scripts/test-compose-auth.ps1 với -Runtime trên Demo, Real và Free.
  Ba khóa công khai khác nhau và không đổi sau khởi động lại từng mode.
  Real tắt nhập, health UP và leagues trả 503 khi chưa công bố. Free chạy
  frontend/tests/free-smoke.mjs đạt 5 giải, 10 tổ hợp giải–mùa. Đối chiếu hash
  57 tệp bản sao chỉ đọc với nguồn trước và sau, không có sai lệch.

Chưa triển khai xác thực JWT, đăng ký hay gửi thư nghiệp vụ. T120 và T121 của 001 vẫn mở.


## Phase 2 — T007–T018

Đối chiếu FR-001–003, FR-006, FR-008–011 và hợp đồng 002 ở mức nền tảng.
Không đổi định danh, lịch, nguồn, công thức hay quy tắc mô phỏng của 001.
Hồi quy P1–P2 kiểm tra nhãn dữ liệu, điều hướng, trạng thái và cập nhật mô phỏng.
Kiểm thử riêng dùng PostgreSQL 19 Testcontainers và Spring SecurityFilterChain thật.

- Trước triển khai, V9 thiếu user_account, GET auth/csrf trả 403 và Vitest chưa
  tìm thấy privateApi. Sau triển khai, các ca này xanh.
- T007, T012 kiểm tra V9 → V10 giữ ID đội mẫu, DB mới, schema Free, khóa ngoại,
  email duy nhất và chỉ mục mã. Compose chỉ nâng DB thử fav002test_pg19.
- T008–T010, T013–T016 kiểm tra GET công khai, catalog trống, coverage không web
  với khóa API rỗng (lỗi MISSING_KEY dự kiến), JWT RS256, sai khóa, kid, thuật toán,
  chủ, mode, thời gian, thu hồi, xác thực qua cookie và viewId cũ.
- T011, T017 kiểm tra 204 và các lỗi 401/403/409/429/503, mất mạng, CSRF, đổi phiên
  và bỏ phản hồi không thuộc phiên. Không thay GET công khai của frontend.
- T018 chạy theo quickstart.md trên Demo. Maven verify đạt 52 unit và 17 IT,
  Vitest 19, Node 2, Playwright 32 với một worker. Tổng 122/122 gồm 107 ca gốc,
  7 IT mới và 8 Vitest mới. Log cục bộ trong backend/target gồm verify2.log,
  node2.log, unit2.log, e2ePhase2.log và upPhase2.log.
- Sau build và khởi động lại, db, backend, frontend và mailpit Healthy. Khóa
  thử giữ nguyên và backend chỉ đọc. Flyway 10 thành công. Mailpit SMTP trả 220.
  Qua Next.js, 10 tuyến công khai đạt, CSRF trả 200 private, no-store.
  POST logout, PUT và DELETE đội với token hợp lệ nhưng thiếu phiên trả 401.
  Origin ngoài danh sách trả 403. Không ghi cookie hay mã xác thực.

Chưa nghiệm thu chức năng tài khoản, gửi thư hoặc đồng bộ yêu thích.
Không thay đổi dữ liệu nguồn Free và không đóng T120, T121 của 001.


## Phase 3 — T019–T036, US1

Ngày 29/12/2026, stack Demo fav002test qua Next.js ở localhost:3000 và Mailpit
ở 127.0.0.1:8025. Không chạy nhập nguồn bóng đá. Backend, frontend, DB và Mailpit
đều Healthy. Các tuyến GET công khai và kiểm tra từ chối mặc định vẫn đạt.

- T019–T025 trước triển khai, ba hợp đồng tài khoản trả 403, Vitest chưa tìm
  thấy AuthDialog. Sau triển khai, kiểm tra qua chuỗi Spring thật và PostgreSQL 19.
- T026–T032 kiểm tra chuẩn hóa email, Argon2id, giới hạn, đăng ký trùng và quá hạn,
  gửi lỗi, lấy lại việc hết lease, phản hồi cũ, tiêu thụ mã đồng thời, mã sai mục
  đích, hết hạn, dùng lại, JWT cookie, xem phiên, logout và thu hồi khi đặt lại.
- T033–T035 xác nhận luồng đăng ký từ Shell qua Mailpit, mở liên kết ở ngữ cảnh
  khác, xóa fragment, tự chọn mật khẩu rồi đăng nhập, tải lại, đăng xuất, khôi phục
  và đăng nhập bằng mật khẩu mới. Trên màn hình hẹp, đăng nhập sai rồi hủy vẫn giữ
  ngày, giải, vị trí và tiêu điểm. Trang xác minh trả no-referrer và CSP.
- T036 chạy Maven verify đạt 53 unit và 22 IT, Vitest 21, Node 2, Playwright 33
  trong lượt đầy đủ và 1 ca bổ sung account-context.spec.js chạy riêng. Tổng 132/132.
  Lượt E2E đầu tiên gửi thư thứ hai khi chưa đủ 60 giây. Sau khi điều chỉnh thời
  điểm yêu cầu trong bài thử, cả hai thư đến Mailpit. Không thay đổi giới hạn ứng dụng.
  Nhật ký cục bộ trong backend/target gồm verify3.log, unit3.log, node3.log,
  e2eFinal3.log và context3.log.

Đây là bằng chứng phần tài khoản SC-006. Không kết luận về lưu mục, đổi phiên
trên nhiều thiết bị hay nghiệm thu người dùng. Các phần này thuộc Phase 4–6.
Không thử gửi thư production. T120 và T121 của 001 vẫn mở.

## Phase 4 — T037–T050 · 29/12/2026

Đối chiếu US1 (2–5), US2, FR-002–005, FR-007, FR-011 và nguyên tắc I–V.
Lịch dùng lại ScheduleRepository của 001. Truy vấn theo tài khoản và ID, giữ
múi giờ, ngày khi chưa biết giờ, mốc xác nhận và cảnh báo dữ liệu cũ. Không
đưa trận mô phỏng vào lựa chọn. Mỗi lần ghi khóa tài khoản rồi kiểm tra phiên
trong giao dịch. Có kiểm thử chờ khóa thật giữa hai phiên PostgreSQL.

| Tiêu chí | Kết quả | Bằng chứng |
|---|---|---|
| SC-001 | 6/6 | Hai loại mục, mỗi loại thử đọc, PUT và DELETE khi là khách qua Next.js với CSRF hợp lệ, đều nhận 401. Nút không hiện dấu riêng, mở lời mời và giữ tiêu điểm khi hủy. |
| SC-002 | 4/4 | Lưu cả đội và trận chỉ cho một dòng lịch. Bỏ trận vẫn thấy qua đội, bỏ đội thì trống. Bỏ trận duy nhất không ảnh hưởng lịch công khai. Hai phiên đọc lại đúng từng dấu. |
| SC-005 | 8/8 | Hai ngữ cảnh Chromium độc lập, mỗi chiều thêm và bỏ đội, thêm và bỏ trận. Mỗi lần ghi trả 204, kiểm tra ngay lần mở đầu tiên trên phiên kia. |
| API-Football | 0 lượt phát sinh | Đường đọc và ghi chỉ dùng PostgreSQL. Stack Demo cô lập không gắn secret nhà cung cấp. |

Kiểm tra cả đổi ngày, nhập lại, tên trùng, mất mạng trước khi ghi và mất phản hồi
sau khi máy chủ xử lý. Giao diện đợi đối chiếu và không gửi lại thao tác.
E2E giả lập cờ ngừng công bố ở phản hồi tóm tắt, bỏ lưu qua API thật.
FavoritesContractIT thay đổi participation trong PostgreSQL thử để kiểm chứng
nhánh này tại nguồn, cùng stale và 503. Kiểm tra quay lại từ chi tiết với ngày
và tiêu điểm đã chọn.

Các kiểm thử mới thất bại trước triển khai. Lượt E2E đầu phát hiện 403 khi
bỏ lưu sau lần lưu thành công vì cookie CSRF đã bị xóa. Đã kiểm thử hồi quy
việc lấy lại mã trước lần ghi tiếp theo. Không thay đổi chính sách bảo mật.

Docker Demo fav002test dùng volume fav002test_pg19. Backend, frontend, db và
Mailpit healthy. Kiểm tra 10 tuyến công khai, chặn mặc định, khởi động lại,
quyền tệp khóa và kiểm tra log đều đạt. Maven verify đạt 53 unit và 27 IT,
Node 2, Vitest 25, Playwright 36. Tổng 143/143, gồm hồi quy lịch và hồ sơ.
Nhật ký cục bộ trong backend/target gồm verifyFinal4.log, node4.log, unit4.log,
upFinal4.log và e2eFinal4.log.

Chưa nghiệm thu thu hồi từ xa trong 30 giây và chuyển tài khoản nhiều vòng
của Phase 5. Chưa đo SC-004 với người dùng thật hay chạy nghiệm thu ba chế độ
của Phase 6. Giữ mở T120 và T121 của 001.

## Phase 5 — T051–T060 · 29/12/2026

Đối chiếu US3, FR-002/006/010 và SC-003/006 của 002. Giữ luồng công khai
của 001, phân tách chủ bằng phiên và viewId. Dữ liệu đo trên Docker Demo
fav002test qua Next.js, Spring Security, PostgreSQL 19 và Mailpit.

### SC-003 — Chuyển người và thu hồi

- T051 và T052 đạt ngay trên phần khóa đã có từ Phase 3–4. Bổ sung kiểm tra
  hạn sau khi lấy khóa và kiểm tra việc thư còn hiệu lực trước SMTP. Kiểm tra
  lại khi SMTP trả về trong giao dịch theo thứ tự chủ, việc, mã, phiên.
- T053 và T054 trước sửa tái hiện 5 lỗi Vitest và hai dấu lưu còn hiện trên
  tab cũ sau đăng xuất. Sau sửa, 10/10 vòng A → khách → B → A đạt trên Chromium,
  gồm tab cũ, Back, mở thẳng, lưu và bỏ lưu từ B, bỏ qua lựa chọn vô chủ.
  Đăng xuất riêng không làm mất phiên thiết bị kia.
- T055–T058 dùng 401 cho phiên hết hạn hoặc thu hồi, 409 cho viewId cũ khi
  PUT, DELETE hoặc đăng xuất. Từ chối cả thao tác đã qua bộ lọc nhưng đang
  chờ khóa sau khi thu hồi commit. Khi đổi người, lịch sử hoặc mất mạng,
  che dữ liệu và hủy yêu cầu cũ. Tín hiệu giữa các tab chỉ là thông báo.
  Đồng hồ giả kiểm tra hạn cục bộ, phản hồi treo, lỗi mạng, 401 và phản hồi muộn.
  Kiểm tra định kỳ mỗi 20 giây không tải lại danh sách nếu phiên không đổi.

| Trang đang mở | Thời gian che dữ liệu sau phản hồi 204 | Kết quả |
|---|---:|---|
| Lịch | 19 687 ms | Đạt |
| Hồ sơ đội | 19 724 ms | Đạt |
| Chi tiết trận | 19 809 ms | Đạt |
| Yêu thích, cố ý giữ phản hồi kiểm tra phiên | 29 769 ms | Đạt |

Đo một lần trên hai ngữ cảnh Chromium bằng MutationObserver khi cả dấu lưu và
email đã biến mất. Mốc đầu là lúc máy thử nhận 204 đặt lại mật khẩu. Cả hai
phiên cũ nhận 401 ngay ở lần GET yêu thích đầu tiên sau đó. Thời gian trên là
độ trễ giao diện trong lượt đo. Hạn nội bộ lấy mốc sớm hơn giữa hết hạn phiên
và 30 giây từ lúc bắt đầu yêu cầu xác nhận thành công gần nhất.

### SC-006 — Đăng ký và khôi phục

Các ca đăng ký, Mailpit, đăng nhập, xác minh, khôi phục và ResetRaceIT đạt.
Liên kết dùng lại, sai mục đích và hết hạn đều bị từ chối. Trong thử nghiệm
đồng thời, lần đổi mật khẩu thắng khóa chặn đăng nhập bằng mật khẩu cũ, thao tác
bỏ lưu đang chờ, lần dùng mã thứ hai và xác nhận thư đến muộn. Mật khẩu mới
đăng nhập được và còn cả đội lẫn trận. T059 dùng đồng hồ cố định kiểm tra
ranh giới 24/48 giờ, chạy dọn lặp và giữ lựa chọn của tài khoản đã xác minh.

### T060 — Hồi quy

Maven verify đạt 53 đơn vị và 31 tích hợp. Vitest đạt 31, Node đạt 2,
Playwright đạt 38 với một worker. Tổng 155/155 gồm hồi quy US1–US2.
Docker Demo có db, backend, frontend và mailpit Healthy sau kiểm tra khởi động lại.
Đạt kiểm tra quyền khóa, log, 10 tuyến công khai và chặn mặc định.
Nhật ký cục bộ trong backend/target gồm verifyFinal5.log, unit5.log,
node5.log, up5.log và e2e5.log.

Chưa nghiệm thu Phase 6, SMTP production, tải, đối chiếu ba chế độ và SC-004
với người dùng thật. T120 và T121 của 001 vẫn mở.

## Phase 6 — Đối chiếu ngày 29/12/2026

**Chặn phát hành.** T071 chưa có staging và quyền gửi SES. T072 chưa có 10 kết quả
thật cho SC-004. Không dùng số đo tự động thay cho người thử. Giữ T120 và T121
của 001 mở độc lập. Khi còn lỗi riêng tư, mất dữ liệu, hồi quy hoặc thiếu bất kỳ
bằng chứng bắt buộc nào, không chuyển sang phát hành.

### T061–T066 — Cấu hình và vận hành

- Trước sửa, ProductionChecks báo thiếu lớp bảo vệ. Kiểm tra mô hình ghép sau đó
  phát hiện mật khẩu DB khởi tạo vẫn được kế thừa. Lớp cuối đã bỏ thông tin này
  ở backend và chọn volume ngoài. Không khởi động production.
- ProductionChecks thử hai cấu hình Real và Free với thông số giả, từ chối
  sai origin, thiếu mount khóa hoặc SMTP, dịch vụ Mailpit và cổng DB công khai.
  ProductionPolicyIT kiểm tra cookie qua HTTPS mô phỏng trên chuỗi Spring thật,
  loại khóa thử, kiểm tra host và TLS, xác minh chuyển tiếp và loại khóa cũ.
  Chưa chứng minh thay khóa trên staging.
- RoleMigrationIT tạo hai bản sao vật lý từ DB V9 thử bằng CREATE DATABASE TEMPLATE.
  Lần đầu kiểm tra bản sao Free dùng sai search_path. Sau khi đặt đúng schema,
  public và free_archive đều nâng cấp qua V10 và V11 bằng tài khoản Flyway riêng.
  Tài khoản web thấy giải, đội và trận cũ, thêm tài khoản được, không tạo hoặc
  xóa bảng, không sửa lịch sử Flyway và không đọc đội của schema kia.
- AuthLoggingTest trước sửa thiếu tín hiệu lỗi. Sau sửa chỉ ghi số lần thử,
  độ tuổi hàng đợi và thời gian giới hạn. Không chuyển nội dung lỗi SMTP vào log.
  Sau tải, Audit không phát hiện mẫu bí mật đã kiểm tra trong log ứng dụng,
  lịch sử hai image hoặc tên tệp trong /app. Không có tệp trace ZIP.
  Trong thử nghiệm 12 tác vụ tranh chấp, tối đa 4 tác vụ vào vùng băm cùng lúc.
  Kiểm tra này đo giới hạn đồng thời, không đo thông lượng đăng nhập.
- T063 dùng bàn phím ở 320 px với lỗi phiên 503, lỗi đăng nhập bằng chữ và
  phản hồi đăng nhập giả lập để kiểm tra vị trí, tiêu điểm và nội dung công khai.
  Luồng sử dụng mật khẩu và thư thật trong môi trường thử được kiểm tra riêng
  qua Mailpit và Next.js.

### T067–T068 — Docker Demo và hồi quy

[Ma trận 162 ca](regression.md) ghi từng tên kiểm thử. Không có ca bỏ qua.

| Bộ thử | Mốc 001 | Thêm từ 002 | Đạt |
|---|---:|---:|---:|
| JUnit | 52 | 3 | 55 |
| PostgreSQL Testcontainers | 10 | 25 | 35 |
| Node | 2 | 0 | 2 |
| Vitest | 11 | 20 | 31 |
| Playwright Chromium | 32 | 7 | 39 |
| Tổng | 107 | 55 | 162 |

Demo chạy qua localhost:3000. Maven verify dùng Java 21.0.9, PostgreSQL 19.0.
Next build trên máy và trong Docker đều đạt. Node trên máy đo là 26.13.0,
ngoài khoảng engines 24.x của frontend. Image Docker dùng Node 24.24.0. Chạy lại Vitest 31/31
và Node 2/2 trong Docker Node 24 đều đạt. Không cộng lặp vào tổng số ca.
Playwright một worker chạy 39 ca trong 3,4 phút. 10 tuyến công khai và chặn
mặc định đạt. Độ trễ che dữ liệu khi thu hồi phiên trên lịch, đội, chi tiết và
yêu thích lần lượt là 19 622, 19 660, 19 771 và 29 722 ms.

Mô phỏng danh sách và chi tiết đều đạt 20/20 thay đổi mỗi lượt, chạy cả lần
đầu và phát lại. Độ trễ lớn nhất tính từ lúc nhận phản hồi tới lúc xác nhận
hiển thị lần lượt 17 và 19 ms cho danh sách, 16 và 17 ms cho chi tiết.
Đồng hồ trình duyệt điều khiển bước 10 giây. Không cảnh báo ở 120 giây, có
cảnh báo ở 121 giây. Đã kiểm tra bản trùng, lỗi về muộn, thứ tự, mất mạng,
khôi phục và hủy bàn 1–0 thành 0–0. match-detail.spec.js phân biệt hai số 0
với hai ô chưa có dữ liệu. Lịch ban đầu không thay đổi sau mô phỏng.

### T069 — Đổi chế độ

Dùng fav002test_pg19, bỏ secret nhà cung cấp, không chạy download, tắt đồng bộ
Real. Cả ba chế độ khởi động lại được và giữ khóa riêng. Real và Free từ chối
cookie Demo cả khi đổi tên cookie. Real thiếu publication trả 503 có thể thử lại.
Coverage không chạy web, không cần khóa JWT hoặc SMTP và trả mã 1 có chủ đích.
Real có 10 MISSING_KEY. Free có 9 NOT_DOWNLOADED và 1 PLAN_RESTRICTION.
Không công bố coverage đầy đủ. Kiểm tra Free qua Chromium đạt 5 giải, 10 cặp
giải và mùa 2023/24–2024/25, hồ sơ, bảng và lịch sử. Đồng bộ 8/8 thay đổi
đội và trận giữa hai ngữ cảnh trình duyệt. Đối chiếu SHA-256 đủ 57 tệp.
Phần yêu thích chỉ dùng PostgreSQL, không phát sinh lượt gọi API-Football.

### T070 — Đo tải trên bản sao Free

Intel Core i7-10875H, 16 CPU logic, RAM máy 64 GiB, Docker 16 CPU và khoảng
31,2 GiB. 100 tài khoản thử có 20 đội và 100 trận mỗi tài khoản, 20 luồng
luân phiên tài khoản. Làm nóng 15 giây rồi đo 300 giây. Đo từ máy chủ Windows
qua Next.js, bao gồm lấy CSRF với mỗi lần ghi. Ngưỡng đề xuất p95 dưới 500 ms
cho từng tuyến. Thời điểm bắt đầu đo 07:29:16 UTC ngày 29/12/2026.

Kết thúc lúc 07:34:16 UTC. Mỗi tuyến hoàn thành 36 531 lượt đo, tổng
182 655 thao tác nghiệp vụ, chưa tính các lượt lấy CSRF. Script kết thúc mã 0.

| Tuyến | p95 (ms) | So với 500 ms |
|---|---:|---|
| GET /favorites/matches theo ngày | 53,21 | Đạt |
| PUT /favorites/teams/{id} | 53,07 | Đạt |
| PUT /favorites/matches/{id} | 53,52 | Đạt |
| DELETE /favorites/teams/{id} | 49,76 | Đạt |
| DELETE /favorites/matches/{id} | 49,20 | Đạt |

Sau tải kiểm tra SQL và đọc lại qua API, cả 100 tài khoản còn 20 đội,
100 trận, không còn mục tạm. Đây là số liệu chạy nội bộ trên một ngày mẫu,
chưa đo mạng bên ngoài hoặc staging. Tài khoản tổng hợp chỉ nằm trong DB thử.

### T071–T073 — Điều kiện nghiệm thu

| Yêu cầu | Đối chiếu |
|---|---|
| FR-001 | Tra cứu công khai, 10 tuyến và kiểm tra khi lỗi phiên đạt |
| FR-002 | Chỉ chủ đã xác minh xem và sửa, SC-001 đạt 6/6, SC-003 đạt 10/10 |
| FR-003 | Mời đăng nhập, giữ ngày, bộ lọc, vị trí và tiêu điểm, không tự lưu |
| FR-004 | Mở lại danh sách theo tài khoản, SC-005 đạt 8/8 trên Demo và Free |
| FR-005 | Không trùng trận, dấu riêng độc lập với đội, SC-002 đạt 4/4 |
| FR-006 | Backend từ chối ngay, bốn màn hình đều dưới 30 giây trong lượt đo SC-003 |
| FR-007 | Nhãn bằng chữ và bàn phím đạt tự động, SC-004 chưa có người thử |
| FR-008 | Tự đăng ký, trùng email, đăng nhập và đăng xuất đạt ở Demo |
| FR-009 | Xác minh chủ động, gửi lại và hết hạn đạt qua Mailpit và IT |
| FR-010 | Đặt lại dùng một lần, hai phiên cũ bị chặn, SC-006 đạt nội bộ, SES chờ T071 |
| FR-011 | Không tự gửi lại, kiểm tra ghi đồng thời và đối chiếu sau lỗi đạt |

| Nguyên tắc | Bằng chứng |
|---|---|
| I. Định danh | ID đội và trận qua nâng cấp V9, tên trùng, cách ly chủ và mode |
| II. Trạng thái mới nhất | 20/20 mỗi lượt, xử lý hủy bàn, trùng và cảnh báo trễ |
| III. Số liệu kiểm chứng được | Phân biệt 0 với thiếu, báo đúng giới hạn nguồn và thời điểm |
| IV. Ngữ cảnh | Hủy, lỗi, đăng nhập thành công, Back và bàn phím giữ vị trí |
| V. Tình huống bất thường | Thu hồi khi chờ khóa, mạng treo, lỗi SMTP, khóa cũ, 503 và thử lại |

T071 cần ghi môi trường và thời điểm, xác nhận quyền gửi, kết quả gửi xác minh
và đặt lại, thời gian thay khóa và đối soát bản sao phục hồi. Không ghi địa chỉ,
khóa hoặc liên kết thật. T072 cần từng mã ẩn danh, thời gian từ lần chọn lưu
đầu tiên tới khi lưu đúng và có cần trợ giúp hay không. Chỉ đạt SC-004 khi ít
nhất 9/10 người hoàn tất độc lập trong 60 giây. Hiện chưa có phép đo.

Nhật ký cục bộ trong backend/target gồm production-policy.log, verify6.log,
node6.log, unit6.log, vitest6.json, next6.log, up6.log, e2e6.log, modes6.log,
freeSmoke6.log, unitNode24.log, archiveNode24.log và load6.log. Xem [cách chạy và quay lui](quickstart.md).

## Phase 7 — T074–T081, 29/12/2026

Chạy trên Compose Demo cô lập `fav002test` qua Next.js, Spring và Mailpit.
Trước khi sửa, ca trì hoãn CSRF, 4 ca Playwright liên quan và phép thử IP
đều thất bại. Hai khách qua Next.js từng bị tính chung 4 lượt.

| Bộ kiểm thử | Đạt | Thay đổi so với Phase 6 |
|---|---:|---|
| Maven unit | 56 | +1 địa chỉ chuyển tiếp |
| Maven integration | 36 | +1 hai worker và phục hồi lease |
| Vitest | 35 | +3 đăng xuất và +1 proxy |
| Node Free | 2 | Giữ nguyên |
| Playwright Demo | 42 | +3 chống nhúng, đăng xuất và ngắt mạng |
| Tổng | 171 | 162 ca cũ và 9 ca mới |

- T074 thử trì hoãn CSRF và POST logout qua pagehide/pageshow, lỗi mạng
  và thử lại bằng viewId ban đầu. Không hiển thị lại email hay mục đã lưu.
- T075 hai trình duyệt kiểm tra 8 thay đổi và đổi ngày sau khi thiết bị kia lưu.
  T076 ngắt mạng sau 204 phía máy chủ cho cả PUT và DELETE, mỗi thao tác chỉ gửi
  một lần. Trình duyệt phải đối chiếu lại trước khi sửa tiếp.
- T077 thử hai địa chỉ kết nối trong mạng Docker với hai header tự khai khác
  nhau. Cả mail-ip và login-ip có hai bộ đếm, mỗi bộ tăng hai. Chưa đo qua
  proxy HTTPS thật. T078 kiểm tra header chống nhúng trên 6 URL HTML.
- T079 chạy trực tiếp Mailpit với thời gian chờ gửi lại thực, mở liên kết
  rồi đóng, từ chối đăng nhập chưa xác minh, gửi lại, xác minh, khôi phục,
  đăng ký trùng, sai mật khẩu và đăng nhập lại.
- T080 chạy MailWorker trên PostgreSQL thử với MailSender giả lập lỗi gửi
  và gián đoạn. Kiểm tra đúng mã còn hiệu lực, thu hồi lease và callback cũ.
  Kiểm tra cấu hình production, cookie, đổi khóa và quyền DB đạt nội bộ.

### T081 — SC-003

Đo cận trên từ trước khi lấy CSRF để đặt lại mật khẩu đến lúc DOM ẩn email,
dấu lưu và cả hàng, liên kết đội hoặc trận riêng trên trang yêu thích.
Điểm bắt đầu sớm hơn commit thu hồi. Hai phiên cũ đọc yêu thích nhận 401
sau phản hồi đặt lại. Ca đổi tài khoản 10 vòng đạt.

| Màn hình | Thời gian ẩn (ms) |
|---|---:|
| Lịch | 19 521 |
| Hồ sơ đội | 19 574 |
| Chi tiết trận | 19 696 |
| Yêu thích, phản hồi kiểm tra phiên bị giữ | 29 641 |

Cả bốn phép đo trên Chromium đều trong 30 giây. Đây là số liệu một lần chạy
trên máy thử. Mốc chậm nhất còn 359 ms trước giới hạn.

### T082 — kiểm tra dữ liệu và tải Free

Chạy `node scripts/test-favorites-load.js` trên bản sao Free cô lập sau khi
giao diện qua kiểm tra 5 giải và 10 cặp giải–mùa. Máy Intel Core i7-10875H,
16 CPU logic, RAM 64 GiB. Docker 16 CPU và 33 522 585 600 byte RAM.
Node v26.13.0 chạy script trên máy chủ. Làm nóng 15 giây, 20 người đồng thời,
100 tài khoản tổng hợp. Đo từ 08:27:22 đến 08:32:22 UTC ngày 29/12/2026.

| Tuyến | Lượt đo | p95 (ms) |
|---|---:|---:|
| GET /favorites/matches | 38 519 | 46,96 |
| PUT /favorites/teams/{id} | 38 519 | 47,73 |
| PUT /favorites/matches/{id} | 38 519 | 47,34 |
| DELETE /favorites/teams/{id} | 38 519 | 44,32 |
| DELETE /favorites/matches/{id} | 38 519 | 43,88 |

Cả 5 tuyến đều dưới 500 ms. Tổng 192 595 thao tác, gồm thời gian lấy CSRF
trong từng phép ghi. Phần đối chiếu nằm ngoài khoảng đo. Cả 100 tài khoản
khớp tập ID ban đầu của 20 đội và 100 trận, không còn mục tạm. Đối chiếu
lịch công khai ngày 17/08/2024 theo Asia/Ho_Chi_Minh cho đúng 7 trận khác
nhau và đúng nguồn lưu trực tiếp hoặc qua đội ở từng tài khoản.

T071 và T072 vẫn chặn phát hành. Giữ nguyên T120 và T121 của 001.

## Phase 8 — T083–T086, 29/12/2026

Thực hiện trên Docker Compose cô lập fav002test với compose.test.yaml cuối cùng.
Trước khi sửa, hai ca Playwright giữ phản hồi đăng xuất và thay đổi lựa chọn
giữa hai truy vấn đều thất bại. Kiểm thử hợp đồng đăng nhập cũng phát hiện
cookie chọn phiên chưa có. Ca đăng ký trùng tích hợp đạt ngay trên mã cũ.

| Nhóm | Kết quả | Bằng chứng cục bộ trong backend/target khi chạy |
|---|---:|---|
| Maven unit | 56/56 | verify8final.log |
| Maven integration | 37/37 | verify8final.log |
| Vitest | 35/35 | unit8.log |
| Node | 3/3 | node --test scripts/auth-proxy.test.js backend/free.test.mjs |
| Playwright Demo | 45/45 | e2e8.log và repeat8.log |

Tổng 176 ca khác nhau. Lượt Maven đầu bị timeout ở ResetRaceIT do MockMvc
gửi lại cookie CSRF đã hết hiệu lực cùng cookie mới. Sau khi chỉ chuyển
cookie phiên còn hiệu lực và CSRF mới, chạy lại toàn bộ Maven thành công.
Lượt Playwright chính đạt 43 ca, ca hai thiết bị nhấn Enter trước khi nút
bỏ lưu được mở khóa. Đợi nút sẵn sàng, kiểm tra DELETE 204 và xác nhận mục
biến mất. Chạy lại ca này và ca bất đồng kéo dài đều đạt. Xem [ma trận](regression.md).

- T083 giữ phản hồi sau khi A đã bị thu hồi, kiểm tra 401, đăng nhập B ở tab
  khác, lưu trận và trả phản hồi cũ. Cả hai tab nhận B, tải lại vẫn thấy
  trận. Đăng xuất B xóa JWT của B. Bộ chọn phiên không cấp quyền.
- T084 thử cả lưu và bỏ lưu giữa hai truy vấn. Khi tập ID tiếp tục khác
  nhau sau một lượt đối chiếu, khóa thao tác và yêu cầu thử lại rõ ràng.
- T085 thử hai IP thực trong mạng Docker, kiểm tra đúng khóa bộ đếm login-ip
  và mail-ip, mỗi IP tăng hai lượt. Ca Node loại bỏ kết quả gộp, tin sai
  header và trường hợp tổng đúng nhưng nguồn sai.
- T086 đăng ký trùng tài khoản đã xác minh còn hạn mức. Đã kiểm tra thông báo
  chung, không cấp phiên, giữ chủ và mật khẩu, không tạo công việc gửi thư.
- SC-003 đo được 19 720, 19 749, 19 826 và 29 808 ms trên lịch, hồ sơ đội,
  chi tiết trận và yêu thích. Mốc lâu nhất còn 192 ms trước giới hạn 30 giây.

Demo, Real và Free qua kiểm tra cô lập, khởi động lại và quyền khóa. Real
trống trả 503 và cho thử lại. Real và Free từ chối JWT Demo. Free đồng bộ
8/8 thay đổi, giao diện hiển thị 5 giải và 10 cặp giải–mùa. Đối chiếu 57 tệp
kho gốc và bản sao không thay đổi. Bốn dịch vụ Free healthy khi kết thúc.
Kết quả nội bộ không thay thế T071, T072 hoặc T120, T121 của 001.
