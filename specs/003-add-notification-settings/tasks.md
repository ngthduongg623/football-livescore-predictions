# Tasks: Thông báo, ưu tiên yêu thích và Cài đặt

**Đầu vào** — [Đặc tả](spec.md), [kế hoạch](plan.md), [nghiên cứu](research.md), [mô hình](data-model.md), [API](contracts/api.md), [giao diện](contracts/ui.md) và [nghiệm thu](quickstart.md).

## Format và Path Conventions

Đường dẫn tính từ gốc kho mã. [P] cho phép chạy song song trong nhóm khi đã có đầu vào chung. Tên tệp chưa tồn tại là đích cần tạo. Dùng phiên bản migration kế tiếp nếu số dự kiến đã được dùng. Các phép thử xuất phát từ SC-001–007 và tình huống bất thường trong đặc tả.

## Phase 1 — Setup

- [X] T001 Kiểm kê trạng thái hiện tại của Demo, Free, Real và ghi kết quả hồi quy 002 trước thay đổi vào specs/003-add-notification-settings/validation.md theo quickstart.md.
- [X] T002 [P] Đối chiếu mẫu hợp lệ từ từng nguồn với mười mã, ghi rõ khả năng xác nhận phạt đền, thu hồi và sai lệch thời gian vào specs/003-add-notification-settings/coverage.md.
- [X] T003 [P] Chọn và khóa phiên bản thư viện Web Push hỗ trợ VAPID trên Java 21 trong backend/pom.xml, kiểm tra tương thích với phụ thuộc hiện có. Tạo phép thử độc lập trong backend/src/test/java/vn/football/notifications/PushSmokeTest.java và xác minh Web Push thật theo quickstart.md trước khi kết thúc nền tảng.
- [X] T004 [P] Chuẩn bị đồng hồ kiểm soát được, tài khoản A/B và trận M, đội X, giải G trong backend/src/test/java/vn/football/notifications/NotificationFixtures.java, dùng đường xuất bản thật và không thêm API điều khiển production.

## Phase 2 — Foundational

- [X] T005 Viết kiểm thử nâng cấp V16 và rollback giao dịch, bảo toàn tài khoản và yêu thích cũ trong backend/src/test/java/vn/football/notifications/NotificationMigrationTest.java. Xác nhận kiểm thử phát hiện thiếu ràng buộc trước khi thêm bảng.
- [X] T006 Tạo bảng giải yêu thích và chỉ mục đảo của cả ba loại trong backend/src/main/resources/db/migration/V17__league_favorites.sql theo [data-model.md](data-model.md) `favorite_league.account_id`, `favorite_league.league_id`, `favorite_league.created_at`.
- [X] T007 Tạo mốc xuất bản, sự kiện, khóa chống trùng theo phạm vi và lịch nhắc trong backend/src/main/resources/db/migration/V18__football_events.sql theo [data-model.md](data-model.md) `fixture_baseline.provider`, `fixture_baseline.fixture_id`, `fixture_baseline.scope`, `fixture_baseline.revision`, `fixture_baseline.confirmed_at`, [data-model.md](data-model.md) `football_event.id`, `football_event.fixture_id`, `football_event.provider`, `football_event.scope`, `football_event.revision`, `football_event.kind`, `football_event.event_key`, `football_event.confirmed_at`, `football_event.received_at` và [data-model.md](data-model.md) `reminder.fixture_id`, `reminder.kickoff_at`, `reminder.due_at`, `reminder.status`.
- [X] T008 Tạo tùy chọn, bộ đếm thứ tự, hộp tin và chỉ mục đọc/dọn trong backend/src/main/resources/db/migration/V19__notification_inbox.sql theo [data-model.md](data-model.md) `event_preference.account_id`, `event_preference.kind`, `event_preference.enabled`, `event_preference.updated_at`, `event_preference.version`, [data-model.md](data-model.md) `account_inbox.account_id`, `account_inbox.last_seq`, [data-model.md](data-model.md) `read_operation.sid`, `read_operation.operation_id`, `read_operation.through_seq` và [data-model.md](data-model.md) `inbox_item.id`, `inbox_item.account_id`, `inbox_item.event_id`, `inbox_item.created_at`, `inbox_item.expires_at`, `inbox_item.read_at`, `inbox_item.seq`.
- [X] T009 Tạo đăng ký và hàng đợi, ràng buộc khóa ngoại và chỉ mục từng phần trong backend/src/main/resources/db/migration/V20__push_delivery.sql theo [data-model.md](data-model.md) `push_device.id`, `push_device.device_token_hash`, `push_device.endpoint`, `push_device.p256dh`, `push_device.auth`, `push_device.enabled`, `push_device.guest_time`, `push_device.last_cutoff`, `push_device.sid`, `push_device.generation`, [data-model.md](data-model.md) `push_challenge.device_id`, `push_challenge.generation`, `push_challenge.challenge_hash`, `push_challenge.expires_at`, `push_challenge.consumed_at` và [data-model.md](data-model.md) `delivery.id`, `delivery.device_id`, `delivery.generation`, `delivery.event_id`, `delivery.digest_date`, `delivery.inbox_id`, `delivery.due_at`, `delivery.deadline`, `delivery.attempt`, `delivery.lease_until`, `delivery.status`.
- [X] T010 Cập nhật phân quyền sau migration trong db/init/production/roles.sql và hướng dẫn áp dụng cho cơ sở đã tồn tại trong specs/003-add-notification-settings/quickstart.md. Kiểm tra riêng vai trò nhập, gửi và web, giữ dữ liệu bóng đá chỉ đọc với web.
- [X] T011 [P] Khai báo mười mã, nhãn tiếng Việt và khả năng từng nguồn theo contracts/api.md trong backend/src/main/java/vn/football/notifications/EventKind.java.
- [X] T012 [P] Chuẩn bị trang Cài đặt công khai với vùng lựa chọn giao diện, đẩy và tùy chọn tài khoản trong frontend/app/settings/page.js, thêm lối vào trong frontend/components/Shell.jsx.
- [X] T013 Mở rộng matcher, bộ lọc phiên, kiểm tra Origin, CSRF, X-Session-View và no-store đúng từng tuyến contracts/api.md trong backend/src/main/java/vn/football/security/SecurityConfig.java. Chạy lại kiểm thử nâng cấp và phân quyền.

**Điểm kiểm tra** — Migration chạy được trên dữ liệu 002. API riêng vẫn từ chối khách. Trang Cài đặt mở được ở cả hai trạng thái đăng nhập.

## Phase 3 — User Story 1: Theo dõi mục yêu thích (P1, MVP)

**Mục tiêu** — FR-001–007, FR-013–014. Tìm nhanh mục đã lưu, nhận đúng tin và quản lý trạng thái đọc khi đẩy đang tắt.

### Kiểm thử trước triển khai

- [X] T014 [P] [US1] Kiểm tra GET tổng hợp/ngày, PUT/DELETE giải, mục không khả dụng, giải trùng tên và phiên sai trong backend/src/test/java/vn/football/favorites/LeagueFavoritesTest.java.
- [X] T015 [P] [US1] Kiểm tra bản lặp, sai thứ tự, đính chính 1–0 thành 0–0, chuyển nguồn, tải kho và rollback trong backend/src/test/java/vn/football/notifications/EventPublicationTest.java.
- [X] T016 [P] [US1] Kiểm tra GET hộp tin, phân trang, quyền A/B, PUT đọc một/tất cả, version tùy chọn, hết 720 giờ và đồng thời trong backend/src/test/java/vn/football/notifications/InboxContractTest.java.
- [X] T017 [P] [US1] Kiểm tra đổi giờ 20:00 sang 21:00, hoãn, hủy, bỏ theo dõi, khởi động lại và hai worker trong backend/src/test/java/vn/football/notifications/ReminderTest.java.
- [X] T018 [P] [US1] Viết kịch bản 7 tổ hợp M/X/G, thứ tự sau lọc, quay lại, hết phiên và giữ nguyên bảng xếp hạng trong frontend/tests/e2e/priority.spec.js.
- [X] T019 [P] [US1] Viết kịch bản 25 tin, bộ đếm, lỗi ghi, tin đến giữa hai lượt làm mới, tin sau mốc chốt và thử lại cùng mã, đổi phiên hai tab và cảnh báo trễ trong frontend/tests/e2e/inbox.spec.js.

### Triển khai

- [X] T020 [US1] Thay cờ phân biệt đội/trận bằng ba loại, đọc và cập nhật giải theo chủ phiên, giữ khóa phiên và tính lặp an toàn trong backend/src/main/java/vn/football/favorites/SelectionRepository.java và backend/src/main/java/vn/football/favorites/FavoritesService.java.
- [X] T021 [US1] Trả leagueIds, savedLeagueId và hợp lý do theo cùng ảnh chụp ngày trong backend/src/main/java/vn/football/favorites/FavoriteScheduleRepository.java. Mở PUT/DELETE leagues và GET mở rộng trong backend/src/main/java/vn/football/favorites/FavoritesController.java.
- [X] T022 [US1] So khớp tập giải và viewId trong frontend/lib/favorites.js, thêm nút lưu/bỏ giải trong frontend/components/FavoriteButton.jsx và frontend/app/leagues/[leagueId]/page.js.
- [X] T023 [US1] Chia ổn định sau lọc, nhóm lại với điểm neo riêng và đủ nhãn trong frontend/components/Schedule.jsx, frontend/app/search/page.js và frontend/app/favorites/page.js. Chạy SC-001.
- [X] T024 [P] [US1] So sánh lịch và chi tiết đã chuẩn hóa, nhận diện diễn biến theo mã nguồn hoặc nhóm thuộc tính và số lần, xử lý thu hồi trong backend/src/main/java/vn/football/notifications/EventDiff.java theo research.md mục 2.
- [X] T025 [P] [US1] Lưu 10 tùy chọn theo tài khoản và version trong backend/src/main/java/vn/football/notifications/PreferenceRepository.java. Mở GET/PUT preferences trong backend/src/main/java/vn/football/notifications/PreferenceController.java, báo giới hạn nguồn.
- [X] T026 [US1] Hợp người nhận theo trận, hai đội và giải, áp dụng tùy chọn tại thời điểm xác nhận, khóa cấp seq và ghi tin cùng giao dịch trong backend/src/main/java/vn/football/notifications/InboxWriter.java. Chuẩn bị điểm nối xếp gửi khi bật đẩy.
- [X] T027 [US1] Ghi mốc và sự kiện đúng nguồn trong giao dịch backend/src/main/java/vn/football/ingestion/ImportPublisher.java với backend/src/main/java/vn/football/matches/FixtureImporter.java và backend/src/main/java/vn/football/ingestion/HighlightlySchedule.java. Bỏ bản cũ, không phát khi nạp lịch sử, chuyển nguồn hoặc đọc mô phỏng.
- [X] T028 [US1] Nối thay đổi thẻ đỏ và thu hồi trong backend/src/main/java/vn/football/matches/MatchDetailImporter.java. Chỉ mở rộng ràng buộc trong backend/src/main/resources/db/migration/V21__penalty_award.sql và ánh xạ quyết định phạt đền nếu có bằng chứng độc lập. Dùng mẫu thử cho nguồn thiếu, không suy từ cú sút.
- [X] T029 [US1] Bổ sung lượt kiểm tra mỗi 60 giây từ trước trận 30 phút đến kết thúc trong backend/src/main/java/vn/football/ingestion/SyncScheduler.java. Gộp truy vấn, giữ dự phòng 5 lượt, đối soát sau trận và không làm mới giả mốc xác nhận.
- [X] T030 [US1] Hẹn và hủy theo giờ đấu trong backend/src/main/java/vn/football/notifications/ReminderScheduler.java. Kiểm tra mỗi 5 giây, xét lại trạng thái, người nhận và tùy chọn ở mốc 15 phút, không nhắc bù.
- [X] T031 [US1] Thực hiện phân trang theo seq, đếm chưa đọc, cập nhật đọc lặp an toàn, khóa account_inbox để chốt last_seq lần đầu theo phiên và operationId, giữ mốc khi thử lại và loại tin hết hạn trong backend/src/main/java/vn/football/notifications/InboxRepository.java.
- [X] T032 [US1] Mở GET notifications và PUT read/read-all với viewId, meta, lỗi đúng hợp đồng trong backend/src/main/java/vn/football/notifications/InboxController.java. Dọn tin hết hạn mỗi phút trong backend/src/main/java/vn/football/security/RetentionJob.java, giữ dấu chống trùng.
- [X] T033 [US1] Mở tuyến notifications trong frontend/lib/privateApi.js, giữ meta, phân biệt xung đột version và phiên. Hủy yêu cầu, xóa dữ liệu khi chuyển phiên trong frontend/lib/sessionGuard.js.
- [X] T034 [US1] Thêm chuông, số chưa đọc và tải lại mỗi 10 giây khi hoạt động trong frontend/components/Shell.jsx và frontend/lib/notifications.js. Đồng bộ lịch, chi tiết, xử lý hồi mạng, hết hạn và cảnh báo 120 giây.
- [X] T035 [US1] Tạo frontend/app/notifications/page.js với trạng thái tải/trống/lỗi, nhãn đọc, tải thêm, đọc từng tin và tất cả, giữ operationId khi thử lại. Khôi phục vị trí theo phiên trong frontend/lib/navigation.js và frontend/app/matches/[matchId]/page.js.
- [X] T036 [US1] Tích hợp 10 công tắc theo tài khoản ở frontend/components/EventPreferences.jsx và frontend/app/settings/page.js. Giữ hoạt động khi tắt đẩy, không gửi bù, phục hồi lựa chọn khi lỗi.
- [X] T037 [US1] Chạy quickstart.md mục 1–3 và 4a khi đẩy tắt và ghi bằng chứng vào specs/003-add-notification-settings/validation.md. Kiểm tra riêng giới hạn Real.

**Kiểm tra độc lập** — SC-001 đủ 7 tổ hợp, SC-002 đủ 20/20 thay đổi trong 30 giây, SC-003 phần 4a không lộ tin sau 10 lần đổi phiên. Tin đã đọc không tăng lại, hết hạn biến mất, bỏ yêu thích giữ lịch sử.

## Phase 4 — User Story 2: Kiểm soát thông báo đẩy (P2)

**Mục tiêu** — FR-004, FR-008–009, FR-011, FR-014. Khách nhận tổng hợp theo giờ chọn. Thành viên chỉ nhận sự kiện đã bật của mục yêu thích.

### Kiểm thử trước triển khai

- [X] T038 [P] [US2] Kiểm thử config, GET/PUT device, confirm, bind và deliveries theo hợp đồng, sai cookie, CSRF, đích không hợp lệ và thử thách hết hạn, sai thế hệ và dùng lại trong backend/src/test/java/vn/football/notifications/PushContractTest.java.
- [X] T039 [P] [US2] Mô phỏng hai tiến trình gửi, đổi phiên, retry, 410, giờ Việt Nam, đổi giờ, ngày trống, ví dụ 12 trận FR-009, giới hạn thử lại và 10 loại × 2 trạng thái với bộ nhận giả trong backend/src/test/java/vn/football/notifications/DeliveryTest.java.
- [X] T040 [P] [US2] Kiểm tra cảnh báo quyền, thiết bị không hỗ trợ, lưu giờ, lỗi đăng ký, tắt khi chờ gửi và đóng tab trong frontend/tests/e2e/push.spec.js. Tách phép đo thật khỏi mô phỏng.

### Triển khai

- [X] T041 [US2] Cấu hình khóa VAPID riêng từng môi trường, cờ tắt mặc định và bí mật chỉ cho bên gửi trong compose.yaml, .env.example và backend/src/main/resources/application.yml. Không đưa khóa riêng vào bản dựng web.
- [X] T042 [US2] Xây dựng đăng ký theo cookie thiết bị, bảo vệ khóa và endpoint, kiểm tra danh sách đích HTTPS, chặn chuyển hướng, giới hạn tần suất trong backend/src/main/java/vn/football/notifications/DeviceService.java.
- [X] T043 [US2] Mở config, GET/PUT device, confirm và bind trong backend/src/main/java/vn/football/notifications/DeviceController.java. Kiểm tra cookie, thế hệ, tiêu thụ thử thách nguyên tử và dọn khi hết hạn. Cấp thử thách một lần, trả 202 khi chờ và xác nhận trong 60 giây theo contracts/ui.md.
- [X] T044 [US2] Gắn phiên hợp lệ, tăng generation và hủy lượt cũ khi tắt, đổi thiết bị, đổi tài khoản, đăng xuất, hết phiên hoặc đặt lại mật khẩu trong backend/src/main/java/vn/football/security/SessionRepository.java và backend/src/main/java/vn/football/notifications/DeviceService.java. Giữ giờ khách và khóa theo ngày, đặt last_cutoff tại thời điểm kết thúc phiên khi trở lại chế độ khách.
- [X] T045 [US2] Xếp lượt gửi cá nhân trong cùng giao dịch với backend/src/main/java/vn/football/notifications/InboxWriter.java, khử trùng và quản lý khóa lô, hạn giữ việc trong backend/src/main/java/vn/football/notifications/DeliveryRepository.java.
- [X] T046 [US2] Lập bản tin khách theo Asia/Ho_Chi_Minh trong backend/src/main/java/vn/football/notifications/DigestScheduler.java. Thực hiện toàn bộ quy tắc FR-009, gồm kiểm tra phiên, chốt khoảng, đếm theo ID, đính chính, thiếu dữ liệu, đổi giờ và lượt trống.
- [X] T047 [US2] Gửi qua VAPID, xử lý thử thách, kiểm tra lại phiên, tùy chọn và generation, tính deadline từ due_at, dừng bàn giao trước giây 40 và giới hạn thời gian sống theo phần còn lại của 60 giây, xử lý 404/410 và hủy quá hạn trong backend/src/main/java/vn/football/notifications/PushWorker.java.
- [X] T048 [US2] Chỉ trả nội dung còn hạn cho đúng thiết bị và phiên trong backend/src/main/java/vn/football/notifications/DeliveryController.java. Tin riêng chỉ truyền mã qua dịch vụ đẩy, đường dẫn mở phải thuộc ứng dụng.
- [X] T049 [US2] Thêm frontend/public/sw.js để xác nhận đăng ký, lấy nội dung, chống trùng theo tag, xóa tin riêng khi đổi phiên và mở đúng trận hoặc lịch tổng hợp. Đóng gói public trong frontend/Dockerfile.
- [X] T050 [US2] Đăng ký worker, kiểm tra quyền, xác nhận trạng thái máy chủ, liên kết lại khi đăng nhập và hủy khi tắt trong frontend/lib/push.js, frontend/components/AuthProvider.jsx và frontend/lib/sessionGuard.js. Không cache nội dung riêng.
- [X] T051 [US2] Thêm frontend/components/PushSettings.jsx vào frontend/app/settings/page.js. Chỉ xin quyền khi bật, cho khách xác nhận giờ HH:mm với gợi ý 07:00 khi chưa đặt, hiển thị đang lưu, bị chặn, không hỗ trợ và cách thử lại.
- [X] T052 [US2] Chạy SC-003 với lượt gửi chờ, SC-004 và SC-007 theo quickstart.md mục 4b, 5, 8. Ghi hai bảng SC-007 và đánh dấu Real chưa đạt nếu thiếu bằng chứng cho bất kỳ loại nào trong specs/003-add-notification-settings/validation.md.

**Kiểm tra độc lập** — Trên thiết bị hỗ trợ đóng tab, mỗi nhóm đạt ít nhất 19/20 lượt trong 60 giây và 0/20 khi tắt. Đúng 20 trường hợp bật/tắt theo loại. Bản tin khách không tạo hộp tin cá nhân.

## Phase 5 — User Story 3: Chọn giao diện (P3)

**Mục tiêu** — FR-010–012. Sáng mặc định, đổi ngay, ghi nhớ trên thiết bị và hiển thị đúng dấu tiếng Việt.

### Kiểm thử trước triển khai

- [X] T053 [P] [US3] Viết kiểm thử hệ điều hành tối, lần đầu sáng, chuyển chế độ, lỗi lưu, tải lại, đổi phiên và giữ ngày/bộ lọc trong frontend/tests/e2e/theme.spec.js.
- [X] T054 [P] [US3] Tạo bộ chữ hoa/thường, đủ sáu thanh NFC/NFD, kiểm tra phông thực dùng và ảnh khi chặn phông chính trong frontend/tests/e2e/vietnamese-fonts.spec.js.

### Triển khai

- [X] T055 [P] [US3] Đóng gói Be Vietnam Pro, Noto Sans và giấy phép trong frontend/public/fonts/ với danh mục tệp ở frontend/public/fonts/manifest.json. Kiểm tra Latin, tiếng Việt, dấu tổ hợp, 400/600/700/900 đứng và nghiêng.
- [X] T056 [P] [US3] Áp dụng lựa chọn trước lần vẽ đầu ở frontend/app/layout.js và frontend/lib/theme.js, mặc định Light, giữ giá trị đã xác nhận nếu lưu lỗi, không làm yếu chính sách bảo mật trang.
- [X] T057 [US3] Khai báo phông nội bộ và biến màu cho hai chế độ trong frontend/app/style.css và frontend/app/globals.css, giữ chiều rộng chữ số tỷ số.
- [X] T058 [P] [US3] Thay màu cố định, kiểm tra chữ, viền, hover, focus, thông báo lỗi trong frontend/app/account.css và frontend/app/profiles.css.
- [X] T059 [P] [US3] Áp dụng màu theo vai trò cho trạng thái trận và bảng xếp hạng trong frontend/components/match-detail.css và frontend/components/standings.css.
- [X] T060 [US3] Gắn lựa chọn Sáng/Tối có nhãn bàn phím trong frontend/components/ThemeSettings.jsx và frontend/app/settings/page.js. Không khởi tạo lại lựa chọn đẩy hoặc làm mất vị trí khi quay lại.
- [X] T061 [US3] Chạy SC-006 và kiểm tra bàn phím, tương phản, không tràn ngang ở 320px và desktop trong frontend/tests/e2e/accessibility.spec.js. Ghi kết quả vào specs/003-add-notification-settings/validation.md.

**Kiểm tra độc lập** — Khách và A đổi chế độ qua lại, tải lại giữ lựa chọn, phông chính và dự phòng hiển thị đúng toàn bộ mẫu ở hai chế độ. Đánh giá chung SC-005 sau khi ghép US2.

## Phase 6 — Polish & Cross-Cutting Concerns

- [X] T062 [P] Theo dõi độ trễ nguồn, thời gian đến hộp tin, tuổi hàng đợi, trùng lặp và lỗi theo loại trong backend/src/main/java/vn/football/notifications/NotificationMetrics.java. Không ghi nội dung, cookie hoặc khóa.
- [X] T063 [P] Kiểm tra tải nhiều người cùng theo giải, tranh chấp cấp seq và dọn dữ liệu sau 720 giờ trong backend/src/test/java/vn/football/notifications/NotificationLoadTest.java. Chạy 1.000 tài khoản × 20 sự kiện và đánh giá theo quickstart.md mục 9 trước khi chọn kích thước lô.
- [X] T064 Chạy toàn bộ lệnh ở specs/003-add-notification-settings/quickstart.md và hồi quy 001/002 trên Demo, Free và bản Real cô lập. Đối chiếu migration, quyền, cấu hình và mẫu nguồn trong specs/003-add-notification-settings/coverage.md.
- [X] T065 Đo SC-005 với 5 khách và 5 thành viên, yêu cầu ít nhất 9/10 tự hoàn tất trong 60 giây. Tổng hợp SC-001–007 và sai lệch chưa đạt trong specs/003-add-notification-settings/validation.md.
- [X] T066 Cập nhật README.md và specs/003-add-notification-settings/quickstart.md với cấu hình, giới hạn dữ liệu, bật lần lượt hộp tin, nhắc và đẩy, cách dừng gửi không phát lại và kết quả diễn tập phục hồi.

## Dependencies & Execution Order

~~~text
Setup T001–T004 → Nền tảng T005–T013
  ├─ US1 T014–T037 → US2 tích hợp cá nhân T045–T052
  ├─ US2 hợp đồng và thiết bị T038–T044
  └─ US3 T053–T061
US1 + US2 + US3 → T062–T066
~~~

- Chạy T001 trước T002–T004. Trong nền tảng, chạy migration theo số, sau T010 có thể tách T011 và T012. Kết thúc T013 trước khi bắt đầu các luồng.
- Trong mỗi luồng, viết nhóm kiểm thử đầu tiên và xác nhận lỗi đúng nguyên nhân, sau đó triển khai và chạy lại. Công việc không có [P] thực hiện theo thứ tự trong nhánh tương ứng.
- US1 có thể nghiệm thu không cần đẩy. US2 có thể chuẩn bị thiết bị sau nền tảng nhưng T045 cần cả T037 và T044. US3 độc lập về chủ đề. Khi ghép dùng thứ tự T036 → T051 → T060 cho frontend/app/settings/page.js. Nếu làm US3 trước, giữ phần điều khiển riêng đến lúc ghép.
- T061 kiểm tra cả trang mới sau khi ghép. T062 và T063 chạy song song, hoàn tất trước T064. Không dùng kết quả mô phỏng để xác nhận độ phủ nguồn thật.

## Parallel Examples

| Luồng | Công việc có thể tách |
|---|---|
| US1 | T014–T019 kiểm thử các tệp riêng. Sau T023, T024 xử lý sự kiện và T025 xử lý tùy chọn |
| US2 | T038 hợp đồng thiết bị, T039 gửi nền, T040 hành vi trình duyệt |
| US3 | T053 và T054 kiểm thử. T055 đóng gói phông song song T056 khởi tạo giao diện. T058 và T059 chia theo nhóm CSS |

## Implementation Strategy

**MVP** hoàn tất T001–T037, trình diễn tài khoản A/B và kiểm tra khi đẩy tắt. Ghi riêng mọi giới hạn dữ liệu thật. Tiếp theo ghép US2, US3 và chạy nghiệm thu chung. Chỉ đánh dấu hoàn thành sau khi có bằng chứng tương ứng với từng tiêu chí. Khi nhiều người cùng làm, phân công theo bảng trên và gom thay đổi tệp dùng chung trước khi chạy lại Playwright.


## Phase 7: Convergence

- [X] T067 CRITICAL Tính giờ xác nhận và cảnh báo 120 giây theo phạm vi lịch, chi tiết liên quan trong InboxRepository.java và trang Thông báo. Kiểm thử một giải mất kết nối trong khi giải khác vẫn cập nhật, kể cả khi phục hồi per Constitution II, FR-007 (partial)
- [X] T068 CRITICAL Chặn lượt đẩy tỷ số đã lỗi thời trong DeliveryRepository.java và DeliveryController.java khi có bản xác nhận mới hơn của cùng trận và nguồn. Giữ lịch sử hộp tin và kiểm thử 1–0 đang retry, đính chính 0–0 rồi nối lại, kể cả khi bản cũ đã bàn giao per Constitution II, FR-007 (partial)
- [X] T069 Xử lý hết hạn ngoại tuyến trong frontend/lib/notifications.js và Shell.jsx để chuông không giữ số cũ, không lặp yêu cầu mỗi 100 ms và đồng bộ lại khi có mạng. Kiểm thử lúc hết 720 giờ với tin chưa đọc nằm ngoài trang đang mở per FR-006, FR-013 (partial)
- [X] T070 Vô hiệu hóa lượt chờ theo tài khoản và loại trong cùng giao dịch tắt tùy chọn ở PreferenceRepository.java. Kiểm tra tắt rồi bật lại trước khi claim, sau khi claim và khi đang chờ retry, giữ nguyên tin cũ trong hộp và các loại khác per FR-014 (partial)
- [X] T071 Truyền mốc kickoff_at trừ 15 phút từ ReminderScheduler.java sang InboxWriter.java cho due_at và deadline của lời nhắc. Kiểm tra worker chạy muộn, dừng bàn giao trước giây 40 và không hiển thị sau giây 60 tính từ mốc nhắc per T047, SC-004 (partial)
- [X] T072 Mở rộng DeliveryTest.java để kiểm tra bộ nhận giả qua PushWorker cho 10 loại × bật/tắt và không gửi bù. Đối chiếu từng loại với thiết bị được cấp quyền và mẫu Real được phép sử dụng trong validation.md và coverage.md. Giữ trạng thái chưa đạt nếu thiếu chứng cứ, chỉ ánh xạ quyết định phạt đền độc lập khi nguồn xác nhận per T039, SC-007 (partial)
- [X] T073 Ưu tiên yêu thích trong toàn bộ kết quả tìm kiếm sau lọc trước khi phân trang, giữ thứ tự ổn định, quyền riêng tư và thứ hạng. Kiểm tra frontend/app/search/page.js với hơn 20 kết quả, lựa chọn ở trang sau và đổi phiên per FR-002, T023 (partial)
- [X] T074 Bổ sung ca DigestScheduler trong DeliveryTest.java với 12 trận gồm 1 hoãn, 1 đang đá, 10 kết thúc có 1 thiếu tỷ số và 1 sửa hai lần. Kiểm thử hai biên, ngày trống, nguồn thiếu, đăng xuất 06:30 trước mốc 07:00, đổi giờ cùng ngày và lưu mốc không gửi bù per FR-009, T039 (partial)
- [X] T075 Kiểm tra câu mẫu và dấu tiếng Việt trên lịch, Thông báo có phiên và Cài đặt trong vietnamese-fonts.spec.js. Đối chiếu phông thực dùng và ảnh ở hai giao diện, hai kích thước, NFC/NFD, kể cả khi chặn Be Vietnam Pro. Ghi kết quả kiểm tra cắt hoặc chồng dấu trong validation.md per SC-006 (partial)


## Phase 8: Convergence

- [X] T076 Đối chiếu các phiên bản Highlightly được phép sử dụng với 10 loại sự kiện trên Real. Khi có bằng chứng quyết định phạt đền độc lập và thu hồi, bổ sung mẫu kiểm thử hồi quy, ánh xạ đã xác minh trong MatchDetailImporter.java và cập nhật EventKind.java. Không suy từ cú đá. Kiểm tra từ nhập nguồn đến hộp tin và thiết bị cho cả bật và tắt, ghi từng kết quả trong coverage.md và validation.md. Giữ “Chưa đạt” cho từng trường hợp thiếu chứng cứ per FR-005, SC-007 (partial)
- [X] T077 Phân biệt mốc trở lại chế độ khách với mốc bản tin đã chốt trong SessionRepository.java, DeviceService.java và DigestScheduler.java mà không dựa vào việc last_cutoff bằng changed_at. Bổ sung ca DeliveryTest.java cho đăng xuất, chưa chốt lần nào, đổi giờ hoặc bật lại đẩy sau hơn 24 giờ. Lần đầu chỉ tính từ mốc muộn hơn giữa lúc trở lại chế độ khách và 24 giờ trước giờ chốt. Lần sau vẫn tính từ lần chốt trước, kể cả khi đổi giờ, không gửi bù hoặc lặp trong ngày per FR-009, T046 (partial)


## Phase 9: Convergence

- [ ] T078 Thu thập chuỗi phiên bản Highlightly được phép dùng cho cả 10 loại, gồm quyết định VAR trao và thu hồi phạt đền độc lập với cú đá. Trên Real cô lập, đối chiếu mốc xác nhận hoặc giờ nhắc với hộp tin và thiết bị đã cấp quyền qua 20 ca bật/tắt. Ghi bằng chứng từng kênh vào coverage.md và validation.md, chỉ công nhận khi bật nhận đúng một tin mỗi kênh và tắt không nhận tin per FR-005, SC-007 (partial)
