# Hồi quy Highlightly ngày 30/12/2026

T162–T165, T167 và T168 dùng phản hồi cố định, PostgreSQL 19 và Docker Compose
riêng `fav002test`. Kết quả nguồn thật nằm ở [biên bản T166](acceptance.md#t166-và-t169-ngày-30122026).

| Phạm vi | Lệnh | Kết quả |
| --- | --- | --- |
| Backend JDK 21 trong backend | `.\mvnw.cmd verify` | 67 đơn vị, 44 tích hợp, 0 lỗi, 0 bỏ qua |
| Kho Free | `node --test backend/free.test.mjs` | 2/2 |
| Frontend trong frontend | `npm.cmd run test:unit`, `npm.cmd run build` | Vitest 35/35 trong 9 tệp, build thành công |
| Chromium trên Demo riêng | `$env:E2E_DOCKER='1'` rồi `npm.cmd run test:e2e -- --workers=1` | Playwright 52/52, gồm ca bảo toàn ID sau hoàn tác |
| Cấu hình và bí mật | `.\scripts\test-compose-auth.ps1 -ProductionChecks`, kiểm tra Runtime trong modes-smoke, `-Audit` cho Free và Demo | Đạt kiểm tra cấu hình, log, quyền khóa, đường dẫn và lịch sử ảnh trong phạm vi script |
| Chế độ | `node frontend/tests/modes-smoke.mjs` | Demo → Real → Free, từ chối cookie chéo, yêu thích Free 8/8, SHA-256 của 57 tệp kho không đổi |
| Free | `node frontend/tests/free-smoke.mjs` | 5 giải, 10 mùa, chi tiết, bảng, đội và lịch sử |
| Báo cáo | `.\scripts\test-highlightly-coverage.ps1` | 14/14, chấp nhận một mẫu, từ chối 13 mẫu sai |
| Bản sao | `docker compose -p hly001rehearsal -f compose.yaml -f compose.real.yaml -f compose.rehearsal.yaml config -q` | Cấu hình hợp lệ, chưa kích hoạt trên bản sao Real |

Sau Free, chạy `.\scripts\test-compose-auth.ps1 -Mode demo -IsolationOnly`
rồi `docker compose -p fav002test -f compose.yaml -f compose.test.yaml up -d --wait --no-build`.
Health trả DEMO. Giữ volume xuyên suốt. Real không có khóa trong bộ thử,
coverage trả mã 1 và 10 MISSING_KEY, lịch trống cho phép thử lại. Free trả
mã 1 với 10 cặp lịch sử theo dự kiến. Hai kết quả này không chứng minh quyền
truy cập Highlightly.

ProviderSwitchIT di trú từ V11, tạo bản sao nghiệp vụ trong schema tạm,
thử sai đợt, chèn lỗi ngay trước ACTIVE, kiểm tra dữ liệu và publication
không đổi, kích hoạt lại với UUID mới rồi hoàn tác sau khi lưu thêm đội.
Hai tài khoản có danh sách riêng. Trận lưu qua cả đội và trận chỉ xuất hiện
một lần. Mục ngoài phạm vi giữ ID. Playwright kiểm tra bỏ lưu với phản hồi
mô phỏng. CoverageTest kiểm tra UUID, cặp trùng, thời hạn lúc kích hoạt và
số sút. HighlightlySchedulerTest dùng đồng hồ cố định cho các mốc 6 giờ,
1 ngày, 7 ngày và ưu tiên việc bị ngắt.

Các log cục bộ trong `backend/target/` gồm `final167.log`, `unit167.log`,
`build167.log`, `pw167.log`, `modes167.log`, `free167.log` và `demo167.log`.
Không dùng các ca kỹ thuật để kết luận nghiệm thu người dùng SC-001–006.

## Phase 24 · T170–T181 · 30/12/2026

Dữ liệu thử nằm trong `CoverageFeed.java` và các mẫu ở
`backend/src/test/resources/provider/highlightly/`. Ca tích hợp tạo phản hồi giả
cho năm giải, hai mùa mỗi giải, gồm một đội chỉ dự play-off. Mọi lệnh ghi
dữ liệu chạy trên PostgreSQL 19 của Testcontainers hoặc dự án Compose fav002test.

| Nhiệm vụ | Ca đối chiếu và kết quả |
| --- | --- |
| T170 | HighlightlyScheduleIT thử đổi vòng và đưa cùng ID vào mùa trước qua refreshSeason. Giao dịch từ chối, ngày đổi hợp lệ vẫn giữ ID. |
| T171, T181 | ProviderSwitchIT chạy các bộ nhập qua CoverageRunner, đọc kết quả chuẩn hóa qua FootballSource. Thử thay ID trận, xóa diễn biến, bảng, hồ sơ và thay liên kết batch. Không công bố dữ liệu sai. |
| T172 | CoverageTest, HighlightlyPlayerIT và ProviderSwitchIT kiểm tra thời gian tương lai, đúng ngưỡng hết hạn, giữ mốc cũ của checkpoint và từ chối bằng chứng đã hết hạn. |
| T173, T178 | ProviderSwitchIT ngắt ở trang thứ hai, tiếp tục bằng UUID mới, kiểm tra 50 mục. Bộ đếm trên client không tăng khi đọc lịch và yêu thích. Đồng hồ giả kiểm tra mốc 6 giờ, ngày và tuần. HighlightlySchedulerTest thêm 400 chi tiết vào hàng đợi. |
| T174 | Thử hai tài khoản trên bản di trú V11, lỗi ngay trước ACTIVE, kích hoạt, lưu thêm đội và trận, hoàn tác, chuyển lại và so sánh ID. |
| T175 | Đối chiếu 18 đội bảng chính và 19 đội có đăng ký. PowerShell từ chối danh sách đúng số lượng nhưng sai ID. |
| T176 | Đổi tên đội ở DB gốc giữa hai lượt. BASE_CHANGED xuất hiện trước khi tăng bộ đếm yêu cầu. |
| T177 | HighlightlyClientTest kiểm tra dự phòng và Retry-After. HighlightlyDetailIT thử QUOTA ở lần lấy thống kê bổ sung, giữ nguyên tổng sút đã xác nhận. |
| T179 | ProductionChecks đặt REAL_SYNC_ENABLED=true khi dựng cấu hình. Overlay vẫn tắt đồng bộ. RoleMigrationIT kiểm tra vai trò web không được sửa import_run, request_budget hoặc đọc sync_due. |
| T180 | Phản hồi thiếu thống kê trả INCOMPLETE_DETAIL, ghi ID mẫu và bốn trường thiếu theo từng lần thử. |

**Giới hạn nghiệm thu.** Dữ liệu Bundesliga và số sút đủ trong mẫu chỉ phục vụ
kiểm thử. Không dùng kết quả của Phase 24 để xác nhận nguồn thật hoặc đánh dấu
T166, T169 và SC-001–006. Các điều kiện còn thiếu nằm trong [acceptance.md](acceptance.md).

Kết quả chạy lại trên JDK 21 và PostgreSQL 19

- `backend/mvnw.cmd verify` từ thư mục backend đạt 69 kiểm thử đơn vị và 44 kiểm thử tích hợp, không có ca bị bỏ qua. Log `backend/target/final181.log`.
- `scripts/test-highlightly-coverage.ps1` đạt 15/15. `scripts/test-compose-auth.ps1 -ProductionChecks` đạt kiểm tra cấu hình Real, Free, cookie, khóa và quyền SQL.
- Vitest đạt 35/35, `node --test backend/free.test.mjs` đạt 2/2.
- `frontend/tests/modes-smoke.mjs` và `frontend/tests/free-smoke.mjs` đạt trên ảnh Docker dựng lại. Demo → Real không khóa → Free → Demo, 8/8 thao tác yêu thích Free, 57 tệp kho giữ nguyên. Log `modes181.log`, `free181.log`, `demo181.log` trong `backend/target/`. Kết quả Playwright 52/52 ở phần trước thuộc lần chạy Phase 23.
