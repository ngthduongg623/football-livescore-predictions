# Tasks: Theo dõi và phân tích kết quả bóng đá

**Phạm vi** — Tính năng `001-track-football`, bản đầu P1 + P2. US1 là mốc chạy thử.
Nghiệm thu bản đầu cần cả US1–US4, FR-001 đến FR-012 và SC-001 đến SC-006.
US5 thuộc P3 và được quản lý trong [002](../002-restrict-favorites/tasks.md).

**Đợt chuyển nguồn ngày 29/12/2026** · [Bắt đầu từ T133](#highlightly).
T001–T132 giữ lịch sử triển khai. Với Real, áp dụng [hợp đồng Highlightly](contracts/highlightly.md)
cho T062, T066 và T120. Kiểm tra đủ trang lịch và bằng chứng đội hình theo mùa
thay cho phép thử trang cuối cầu thủ riêng của API-Football.

**Tài liệu đầu vào** — [Đặc tả](spec.md), [kế hoạch](plan.md), [nghiên cứu](research.md),
[mô hình dữ liệu](data-model.md), [API](contracts/api.md), [giao diện](contracts/ui.md),
[hướng dẫn kiểm chứng](quickstart.md) và [nguyên tắc](../../.specify/memory/constitution.md).

**Cách thực hiện** — Đường dẫn tính từ gốc repo. Mỗi dòng là một việc.
`[P]` cho phép làm song song trong nhóm ghi ở cuối khi đã đủ đầu vào.
`[USn]` trỏ tới câu chuyện tương ứng trong đặc tả. Viết kiểm thử trước phần
triển khai của từng luồng, xác nhận lỗi đúng nguyên nhân rồi chạy lại sau khi sửa.
Chỉ đánh dấu hoàn thành khi có kết quả kiểm tra tương ứng.

## Phase 1: Setup — Khởi tạo dự án

**Mục tiêu** — Có thể dựng hai ứng dụng và khởi động cơ sở dữ liệu cục bộ.

- [X] T001 [P] Khởi tạo Spring Boot 4.2.x, JDK 21, Maven Wrapper 3.9.x trong `backend/pom.xml`, `backend/mvnw.cmd` và `backend/src/main/java/vn/football/FootballApplication.java`. Khai báo MVC, RestClient, JDBC, pgJDBC, Flyway kèm mô-đun PostgreSQL, JUnit, MockMvc và Testcontainers theo research.md.
- [X] T002 [P] Khởi tạo Next.js 16 App Router, React 19 và JavaScript/JSX trên Node.js 24.15+ dòng 24 trong `frontend/package.json`, `frontend/package-lock.json` và `frontend/app/layout.js`. Khai báo lệnh dev, build, start và đặt ngôn ngữ trang là tiếng Việt.
- [X] T003 [P] Tạo `compose.yaml`, `db/init/01-demo.sql`, `.env.example` và quy tắc loại trừ trong `.gitignore`. Dùng postgres:19.0, volume football_pg19 gắn tại /var/lib/postgresql, kiểm tra sẵn sàng và khởi tạo football cùng football_demo theo quickstart.md. Giữ bí mật ở môi trường cục bộ.
- [X] T004 [P] Thiết lập hồ sơ local, demo, coverage và real trong `backend/src/main/resources/application.yml`. Đọc cấu hình cục bộ từ gốc dự án, giới hạn demo ở football_demo, tắt nhập thật trong demo và tắt máy chủ web khi chạy coverage.
- [X] T005 [P] Cấu hình chuyển tiếp /api/v1 tới Spring Boot trong `frontend/next.config.js`. Cài Vite, Vitest, plugin React, jsdom, Testing Library và Playwright trong `frontend/package.json`, cập nhật khóa npm, thêm scripts test:unit và test:e2e, cấu hình `frontend/vitest.config.js` và `frontend/playwright.config.js`.

**Kiểm tra** — Compose báo db sẵn sàng, hai cơ sở dữ liệu tồn tại, Maven biên dịch
và npm ci cài được các phiên bản đã khóa.

## Phase 2: Foundational — Dữ liệu và hạ tầng dùng chung

**Mục tiêu** — Hoàn thành nền tảng T006–T019 trước các câu chuyện. Các bài kiểm tra
ở giai đoạn này dùng PostgreSQL 19 và phản hồi nguồn cố định, chạy được khi chưa có khóa thật.

- [X] T006 [P] Viết `backend/src/test/java/vn/football/DatabaseIT.java` theo quickstart.md, cấu hình Failsafe trong `backend/pom.xml` chạy các lớp `*IT` khi verify trên postgres:19.0. Kiểm tra phiên bản, migrate từ trống, khởi động lại, validate, đọc lại thời điểm UTC, số 0 và NULL trên dữ liệu trận.
- [X] T007 [P] Viết `backend/src/test/java/vn/football/ingestion/ImportIT.java` cho nhập trùng, hai lần nhập chồng nhau, hết hạn quyền chạy, lỗi giữa các trang, dữ liệu lùi mốc và phục hồi từ bản đã công bố.
- [X] T008 [P] Viết `backend/src/test/java/vn/football/ingestion/CoverageTest.java` với phản hồi cố định ở `backend/src/test/resources/provider/coverage.json`. Kiểm tra 10 cặp, sai mùa, thiếu số liệu cùng trận, bị chặn trang cuối, HTTP 200 kèm lỗi và hết hạn mức.
- [X] T009 [P] Tạo `backend/src/main/resources/db/migration/V1__imports.sql` cho lần nhập, vùng tạm theo lần nhập và nguồn gốc bản công bố (import_id, fetched_at, source_updated_at, confirmed_at). Áp dụng khóa, chỉ mục và kiểu thời gian theo [data-model.md](data-model.md#khóa-và-phạm-vi) — `import_run.id`, `import_run.provider`, `import_run.scope`, `import_run.generation`, `import_run.started_at`, `import_run.lease_until`, `import_run.completed_at`, `import_run.status`, `import_run.page_cursor`, `import_run.error_code`.
- [X] T010 [P] Tạo danh mục giải, mùa, giai đoạn, đội và quan hệ tham dự trong `backend/src/main/resources/db/migration/V2__catalog.sql`. Áp dụng các ràng buộc theo [data-model.md](data-model.md#khóa-và-phạm-vi) — `league.id`, `league.provider`, `league.external_id`, `league.name`, `league.country`, `season.id`, `season.league_id`, `season.start_year`, `season.starts_on`, `season.ends_on`, `season.label`, `season.is_current`, `season.coverage`, `stage.id`, `stage.season_id`, `stage.name`, `stage.group_code`, `stage.has_table`, `team.id`, `team.provider`, `team.external_id`, `team.name`, `participation.season_id`, `participation.team_id`.
- [X] T011 [P] Tạo `backend/src/main/resources/db/migration/V3__fixtures.sql` cho lịch, tỷ số, khóa tham chiếu và các chỉ mục tra theo ngày, đội và mùa theo [data-model.md](data-model.md#khóa-và-phạm-vi) — `fixture.id`, `fixture.provider`, `fixture.external_id`, `fixture.season_id`, `fixture.stage_id`, `fixture.round`, `fixture.home_id`, `fixture.away_id`, `fixture.kickoff_at`, `fixture.scheduled_date`, `fixture.schedule_zone`, `fixture.status`, `fixture.home_goals`, `fixture.away_goals`, `fixture.home_pen`, `fixture.away_pen`, `fixture.finished_at`.
- [X] T012 [P] Triển khai `backend/src/main/java/vn/football/ingestion/FootballClient.java` dùng RestClient và khóa phía máy chủ. Xử lý phân trang, lỗi trong thân phản hồi, hạn mức, thời gian chờ và thử lại theo research.md. Che khóa trong log.
- [X] T013 [P] Chuẩn hóa JSON, mã dạng chuỗi, thời gian UTC, meta, dữ liệu cũ và lỗi 400/404/409/503 trong `backend/src/main/java/vn/football/api/ApiResponse.java` và `backend/src/main/java/vn/football/api/ApiExceptionHandler.java`. Kiểm tra phản hồi bằng `backend/src/test/java/vn/football/api/ApiContractTest.java` theo contracts/api.md.
- [X] T014 [P] Tạo `frontend/lib/api.js`, `frontend/lib/navigation.js` và `frontend/components/DataState.jsx` cho tải, rỗng, lỗi, thử lại, nhãn dữ liệu mẫu, mốc xác nhận, bỏ phản hồi muộn và khôi phục bộ lọc, vị trí cuộn theo contracts/ui.md.
- [X] T015 Triển khai `backend/src/main/java/vn/football/ingestion/ImportPublisher.java` với cấp và gia hạn quyền chạy, tiếp quản khi hết hạn, kiểm tra phiên bản nguồn, tải đủ trang trước giao dịch công bố và giữ bản cuối khi lỗi. Chạy lại T007.
- [X] T016 Triển khai `backend/src/main/java/vn/football/ingestion/CoverageRunner.java` theo research.md. Tra giải theo nước và tên, xác định hai mùa, kiểm tra lịch, kết quả, bảng, diễn biến, số sút và hồ sơ, thử trang đầu/cuối. Xuất `backend/target/coverage-report.json` với lý do từng cặp và mã thoát khác 0 khi thiếu điều kiện. Chạy lại T008.
- [X] T017 Tạo `backend/src/main/java/vn/football/catalog/CatalogImporter.java` và `backend/src/main/java/vn/football/catalog/LeagueController.java` để nhập danh mục theo khóa nguồn, nhập và kiểm tra ngày bắt đầu, kết thúc từng mùa, chuyển mùa nguyên tử và phục vụ GET /leagues kèm mùa, bảng, giai đoạn theo contracts/api.md.
- [X] T018 Nạp dữ liệu mẫu có thể chạy lại bằng `backend/src/main/java/vn/football/ingestion/DemoLoader.java` và `backend/src/main/resources/demo/catalog.sql` cho hai giải, hai mùa và hai bảng. Nạp lần lượt các tệp mẫu của từng câu chuyện khi đã có lược đồ tương ứng. Từ chối nạp mẫu khi kết nối sai cơ sở dữ liệu.
- [X] T019 Tạo lịch nhập trong `backend/src/main/java/vn/football/ingestion/SyncScheduler.java` theo research.md. Điều phối các bộ nhập theo phạm vi, ngân sách và thứ tự phụ thuộc, hỗ trợ chế độ theo đợt. Kiểm tra tách hồ sơ và chu kỳ bằng `backend/src/test/java/vn/football/ingestion/SyncSchedulerTest.java`.

**Điểm kiểm tra** — Chạy T006–T008 trên lược đồ chung, kiểm tra /leagues ở chế độ
demo và thành phần hiển thị lỗi. Chạy lại T006 sau mỗi migration bổ sung.
Với Highlightly, chạy probe tại T144 rồi coverage tại T166 sau US1–4
trước khi nhập hàng loạt. Các luồng demo tiếp tục độc lập.

## Phase 3: User Story 1 — Lịch, kết quả và mô phỏng (P1, MVP)

**Mục tiêu** — FR-001 đến FR-004 và phần điều hướng mô phỏng của FR-005.
Tra cứu theo ngày địa phương, xem kết quả thật và trải nghiệm mô phỏng độc lập.

**Kiểm tra độc lập** — Từ lịch hai giải, lọc ngày và giải, thử đổi lịch qua nửa đêm.
Ở ngày trống, mở kịch bản goal-review, xem danh sách và chi tiết, thử hủy bàn,
mất kết nối và chạy lại. Đối chiếu SC-001 đến SC-003 trong quickstart.md.

### Kiểm thử

- [X] T020 [P] [US1] Viết `backend/src/test/java/vn/football/matches/ScheduleIT.java` cho GET /matches theo ngày, múi giờ, giải, ngày đổi độ dài, trận hoãn, chưa rõ giờ, luân lưu, phút hiện tại null, dữ liệu cũ, ngày biên và ngoài phạm vi có hoặc không lọc giải. Phân biệt 200 rỗng, 400 DATE_OUT_OF_RANGE và 503.
- [X] T021 [P] [US1] Viết `backend/src/test/java/vn/football/simulation/SimulationContractTest.java` cho danh sách kịch bản, bản đầy đủ tại giây 0, mốc hủy bàn, kết thúc, lỗi 400/404/409 và cấm lưu đệm.
- [X] T022 [P] [US1] Dùng đồng hồ giả trong `frontend/tests/unit/simulation.test.js` cho chuỗi bản 7, 8, 7, 8, phản hồi từ lần trước, mất kết nối, xác nhận quá hạn tại giây 121 và phục hồi.
- [X] T023 [P] [US1] Viết `frontend/tests/e2e/schedule.spec.js` và `frontend/tests/e2e/simulation.spec.js` để kiểm tra ngày trống, đổi ngày ngoài phạm vi giữ bộ lọc, phút null/0, chạy lại và nhãn chế độ. Dùng demo để đo độ trễ từng bản theo revision ở cả hai màn hình và xác nhận mô phỏng tách khỏi lịch mẫu.

### Triển khai

- [X] T024 [P] [US1] Tạo `backend/src/main/java/vn/football/matches/FixtureImporter.java` và `backend/src/main/resources/demo/fixtures.sql` cho lịch, kết quả, hoãn và đổi ngày. Giữ trống ngày 2026-07-02 theo Asia/Ho_Chi_Minh. Ánh xạ trạng thái, cập nhật theo mã trận, giữ riêng tỷ số luân lưu và đăng ký đồng bộ lịch với T019.
- [X] T025 [P] [US1] Tạo `backend/src/main/resources/scenarios/goal-review.json` gồm nhiều trận, ít nhất 20 cập nhật có thể quan sát riêng ở chu kỳ truy vấn 10 giây, các mốc phút null, 0 và 12, bàn bị hủy, nghỉ giữa hiệp, tạm dừng và kết thúc. Định nghĩa scenarioId, version và các mốc theo [data-model.md](data-model.md#kịch-bản-và-lần-chạy-mô-phỏng).
- [X] T026 [P] [US1] Tạo `frontend/lib/time.js` và `frontend/components/MatchCard.jsx` hiển thị giờ theo thiết bị, phút mô phỏng theo quy tắc null và 0 của contracts/ui.md, trạng thái chữ, bàn thắng và luân lưu. Nhận rõ chế độ và đường dẫn từ màn hình gọi.
- [X] T027 [US1] Triển khai `backend/src/main/java/vn/football/matches/ScheduleRepository.java` và `backend/src/main/java/vn/football/matches/ScheduleController.java` cho GET /matches. Xác định phạm vi theo mùa và ngày trận địa phương, áp dụng DATE_OUT_OF_RANGE cùng supportedRanges theo contracts/api.md. Tính hai mốc đầu ngày theo tz, nhóm theo giải, xử lý giờ thiếu và sắp xếp ổn định theo contracts/api.md.
- [X] T028 [US1] Triển khai `backend/src/main/java/vn/football/simulation/ScenarioService.java` và `backend/src/main/java/vn/football/simulation/SimulationController.java` cho GET /simulations và /simulations/{scenarioId}/snapshot. Kiểm tra đầu vào, trả toàn bộ trận với revision, confirmedSecond, finished và runId theo [data-model.md](data-model.md#kịch-bản-và-lần-chạy-mô-phỏng) và contracts/api.md.
- [X] T029 [US1] Xây lịch trong `frontend/app/page.js` với ngày mặc định, múi giờ, lọc theo giải, xóa lọc, nhãn dữ liệu, cảnh báo lỗi và lối mở mô phỏng kể cả khi trống. Hiện khoảng hỗ trợ khi ngày ngoài phạm vi, giữ giải khi đổi ngày. Dùng API từ T017 và T027.
- [X] T030 [US1] Triển khai `frontend/lib/simulation.js` và `frontend/app/simulations/layout.js` với trạng thái dùng chung theo [data-model.md](data-model.md#kịch-bản-và-lần-chạy-mô-phỏng). Truy vấn ngay, mỗi 10 giây và sau phục hồi, áp dụng quy tắc phiên bản, cảnh báo, kết thúc và hủy truy vấn theo contracts/api.md.
- [X] T031 [US1] Tạo `frontend/app/simulations/page.js` và `frontend/app/simulations/[matchId]/page.js` để chọn, bắt đầu, lọc trận, xem tỷ số và diễn biến, trở về lịch, chạy lại với phiên mới. Giữ nhãn “Mô phỏng” và xử lý mở chi tiết khi thiếu phiên.
- [X] T032 [US1] Chạy lại T020–T023 với hồ sơ demo theo `specs/001-track-football/quickstart.md`. Đo riêng từng cập nhật từ lúc nhận đến lúc hiển thị đúng, yêu cầu 20/20 bản đạt tối đa 30 giây mỗi bản trên từng màn hình. Kiểm tra giây 120/121 và so sánh lịch, kết quả mẫu trước và sau mô phỏng. T066 đối chiếu nguồn thật.

**Điểm kiểm tra** — Có thể trình diễn US1 độc lập. Các bước đối chiếu dữ liệu thật
và đo với người xem nằm trong giai đoạn nghiệm thu chung.

## Phase 4: User Story 2 — Diễn biến và thống kê (P2)

**Mục tiêu** — FR-005 đến FR-007. Từ lịch mở chi tiết, xem sự kiện và so sánh
hai đội trên cùng trận. Dùng chung cách trình bày cho chi tiết mô phỏng.

**Kiểm tra độc lập** — Mở trực tiếp trận mẫu có phút 45+2, thay người phút 50,
bàn bị hủy, sút trúng đích 6 và 3, thẻ đỏ 0 và thiếu kiểm soát bóng. Thử quay lại
lịch đã lọc. Đối chiếu SC-004.

### Kiểm thử

- [X] T033 [P] [US2] Viết `backend/src/test/java/vn/football/matches/MatchDetailIT.java` kiểm tra GET /matches/{matchId}, phút hiện tại null nhưng sự kiện vẫn có phút, sự kiện cùng phút, bù giờ, thứ tự hiệp, thiếu người liên quan, hủy bàn, nhập lại, thiếu cả dòng thống kê và mã lạ.
- [X] T034 [P] [US2] Viết `frontend/tests/e2e/match-detail.spec.js` kiểm tra cột đúng đội, 0 và “Chưa có dữ liệu”, kết quả luân lưu, quay lại đúng vị trí và trường hợp trận rời bộ lọc.

### Triển khai

- [X] T035 [P] [US2] Tạo `backend/src/main/resources/db/migration/V4__players.sql` cho định danh cầu thủ dùng chung với US4 theo [data-model.md](data-model.md#khóa-và-phạm-vi) — `player.id`, `player.provider`, `player.external_id`, `player.name`.
- [X] T036 [P] [US2] Tạo `backend/src/main/resources/db/migration/V5__match_details.sql` cho khóa và ràng buộc diễn biến, thống kê theo [data-model.md](data-model.md#khóa-và-phạm-vi) — `match_event.fixture_id`, `match_event.event_key`, `match_event.period`, `match_event.minute`, `match_event.added_minute`, `match_event.ordinal`, `match_event.kind`, `match_event.team_id`, `match_event.player_id`, `match_event.related_player_id`, `match_event.revoked`, `match_stats.fixture_id`, `match_stats.team_id`, `match_stats.possession_pct`, `match_stats.shots`, `match_stats.shots_on_target`, `match_stats.corners`, `match_stats.yellow_cards`, `match_stats.red_cards`.
- [X] T037 [P] [US2] Tạo `frontend/components/MatchDetail.jsx` hiển thị diễn biến theo thứ tự hợp đồng, nhãn bàn bị hủy, phút bù giờ, luân lưu và các cặp chỉ số có đơn vị. Dùng cho cả hai chế độ qua dữ liệu truyền vào.
- [X] T038 [US2] Thêm `backend/src/main/java/vn/football/matches/MatchDetailImporter.java` và `backend/src/main/resources/demo/details.sql`. Đọc sự kiện và thống kê sau khi trận kết thúc, thay tập sự kiện khi thiếu mã ổn định, đối chiếu đội, cập nhật thiếu sau 6 giờ và đối soát hằng ngày qua T019.
- [X] T039 [US2] Triển khai `backend/src/main/java/vn/football/matches/MatchDetailRepository.java` và `backend/src/main/java/vn/football/matches/MatchDetailController.java` trả Detail với Match.minute null và phút riêng của từng sự kiện theo contracts/api.md, giữ mốc xác nhận, trạng thái cũ và các chỉ số thiếu.
- [X] T040 [US2] Tích hợp `frontend/app/matches/[matchId]/page.js`, `frontend/app/page.js` và `frontend/app/simulations/[matchId]/page.js` với T037. Khôi phục ngày, lọc và vị trí, giữ chi tiết mô phỏng trong phiên hiện hành.
- [X] T041 [US2] Chạy T006, T033–T034 và kiểm tra lại T023 theo `specs/001-track-football/quickstart.md`. Đối chiếu thứ tự sự kiện, số liệu hai đội và kết quả sau khi quay lại.

**Điểm kiểm tra** — Từ mã trận mẫu có thể đọc đủ thông tin để trả lời đội nào sút
trúng đích nhiều hơn và giải thích chỉ số nào còn thiếu.

**Kết quả T041** — Maven verify đạt 28 kiểm thử đơn vị và 5 kiểm thử tích hợp
trên PostgreSQL 19. Vitest đạt 11/11, Playwright Chromium đạt 16/16 trên bản
dựng Next.js với backend demo. Hai lượt mô phỏng trên hai màn hình đạt
80/80 lần cập nhật. Với ngày 2026-12-28 theo Asia/Ho_Chi_Minh, trận kết thúc
của Giải mẫu Bắc có tỷ số 1–1, luân lưu 4–3, sút trúng đích 6–3, thẻ đỏ 0–0
và thiếu dữ liệu kiểm soát bóng. Đã kiểm tra cả hai cách quay lại và trường
hợp trận rời bộ lọc.

**Đối chiếu T072, T081, T087, T096 và T100** — Đã kiểm tra giao diện dùng chung
và luồng REAL với phản hồi cố định, gồm lỗi nhập và phục hồi. Chưa có khóa
API-Football để đối chiếu với trận thật. Giữ mở năm mục này cho đến khi
kiểm chứng nguồn tại T062 và T066. Phần đo với người dùng thuộc T067.

## Phase 5: User Story 3 — Bảng xếp hạng (P2)

**Mục tiêu** — FR-008. Tra bảng chính thức theo giải, mùa và giai đoạn.

**Kiểm tra độc lập** — Chọn hai mùa và hai bảng mẫu. So sánh thứ tự khi bằng điểm,
điểm bị trừ, mốc xác nhận và giai đoạn loại trực tiếp theo SC-005.

### Kiểm thử

- [X] T042 [P] [US3] Viết `backend/src/test/java/vn/football/standings/StandingsIT.java` cho GET /leagues/{leagueId}/standings, tổ hợp mùa/bảng sai, thiếu lựa chọn, trừ điểm, đồng điểm, lỗi nhập một phần và giai đoạn không có bảng.
- [X] T043 [P] [US3] Viết `frontend/tests/e2e/standings.spec.js` kiểm tra đổi mùa, đổi bảng liên tiếp, phản hồi cũ về sau, mốc công bố và thứ hạng từ nguồn.

### Triển khai

- [X] T044 [P] [US3] Tạo `backend/src/main/resources/db/migration/V6__standings.sql` cho bản công bố bảng và các dòng tham chiếu đội theo [data-model.md](data-model.md#khóa-và-phạm-vi) — `table_snapshot.id`, `table_snapshot.stage_id`, `table_snapshot.published_at`, `table_snapshot.confirmed_at`, `table_snapshot.import_id`, `table_row.snapshot_id`, `table_row.team_id`, `table_row.rank`, `table_row.played`, `table_row.won`, `table_row.drawn`, `table_row.lost`, `table_row.goals_for`, `table_row.goals_against`, `table_row.goal_difference`, `table_row.points`.
- [X] T045 [P] [US3] Dựng `frontend/components/StandingsTable.jsx` với tiêu đề, toàn bộ cột theo contracts/api.md, thời điểm, nhãn dữ liệu cũ và lý do thiếu bảng khi đá loại trực tiếp.
- [X] T046 [US3] Tạo `backend/src/main/java/vn/football/standings/StandingsImporter.java` và `backend/src/main/resources/demo/standings.sql` cho bảng chính thức và mẫu chuyển bảng. Công bố trọn bảng theo giai đoạn, giữ thứ hạng và án phạt, cập nhật theo lịch T019.
- [X] T047 [US3] Triển khai `backend/src/main/java/vn/football/standings/StandingsRepository.java` và `backend/src/main/java/vn/football/standings/StandingsController.java` trả bản thành công mới nhất, kiểm tra phạm vi giải, mùa, bảng và phân biệt hasTable=false với lỗi nguồn.
- [X] T048 [US3] Tạo `frontend/app/leagues/[leagueId]/page.js` và liên kết từ nhóm giải trong `frontend/app/page.js`. Cập nhật tiêu đề, lựa chọn, bảng và URL đồng thời, bỏ lựa chọn không hợp lệ sau khi đổi phạm vi.
- [X] T049 [US3] Chạy T006, T042–T043 theo `specs/001-track-football/quickstart.md` và đối chiếu bốn trường hợp SC-005 bằng dữ liệu cố định trước khi kiểm tra các bảng thật.

**Điểm kiểm tra** — Người xem tra được thứ hạng và điểm từng mùa ngay cả khi
lần làm mới gần nhất thất bại và bảng trước vẫn còn.

**Kết quả T049** — PostgreSQL 19.0, migration V6 và StandingsIT đạt. Playwright
đối chiếu đủ bốn tình huống SC-005 trên mẫu cố định, kiểm tra thêm phản hồi
đến muộn, cảnh báo dữ liệu cũ và giai đoạn loại trực tiếp. Đối chiếu bảng
chính thức hai mùa của cả năm giải vẫn chờ quyền nguồn tại T062 và T066.

## Phase 6: User Story 4 — Tìm kiếm, đội, cầu thủ và phong độ (P2)

**Mục tiêu** — FR-009, FR-010, FR-011, FR-012 và lối vào từ đội của FR-005.
Tra cứu đúng đối tượng và xem thành tích theo đội, giải, mùa.

**Kiểm tra độc lập** — Tìm hai cầu thủ trùng tên, chọn đúng người từng chuyển đội.
Đổi giữa đội ghi 3 bàn và đội ghi 2 bàn. Tính tay phong độ từ sáu trận, thử thêm
đội có ba trận và đội chưa đá. Đối chiếu SC-006.

### Kiểm thử

- [X] T050 [P] [US4] Viết `backend/src/test/java/vn/football/catalog/CatalogIT.java` cho GET /search, /teams/{teamId}, /players/{playerId}. Kiểm tra Match.minute null trong lịch và kết quả của đội, phân trang, tìm chuỗi con, tên trùng, sai phạm vi, chuyển đội và lỗi nhập giữa trang.
- [X] T051 [P] [US4] Viết `backend/src/test/java/vn/football/matches/FormTest.java` cho sân khách, luân lưu, cùng giờ, trận bị hoãn, dưới năm trận, đủ sáu trận và ví dụ 3 thắng, 1 hòa, 1 thua trong data-model.md.
- [X] T052 [P] [US4] Viết `frontend/tests/e2e/profiles.spec.js` cho tìm kiếm, mở đội từ bảng, sang trận hoặc cầu thủ, thay đổi đội cùng mùa rồi quay lại đúng ngữ cảnh.

### Triển khai

- [X] T053 [P] [US4] Tạo `backend/src/main/resources/db/migration/V7__player_season_team.sql` cho hồ sơ theo đội và mùa theo [data-model.md](data-model.md#khóa-và-phạm-vi) — `player_season_team.player_id`, `player_season_team.season_id`, `player_season_team.team_id`, `player_season_team.position`, `player_season_team.appearances`, `player_season_team.goals`, `player_season_team.assists`.
- [X] T054 [P] [US4] Tạo `backend/src/main/java/vn/football/matches/FormService.java` chọn và tính kết quả theo góc nhìn đội, trả thứ tự, cỡ mẫu và tổng W/D/L theo [data-model.md](data-model.md#trạng-thái-trận-và-quy-tắc-tính). Chạy T051.
- [X] T055 [US4] Triển khai `backend/src/main/java/vn/football/catalog/PlayerImporter.java` và `backend/src/main/resources/demo/players.sql` cho từng dòng của cầu thủ theo giải, đội và mùa, đồng bộ đủ trang qua T019. Dùng lại định danh từ T035 và giữ hồ sơ trước khi lỗi nguồn.
- [X] T056 [US4] Triển khai `backend/src/main/java/vn/football/catalog/ProfileRepository.java` và `backend/src/main/java/vn/football/catalog/ProfileController.java` cho đội hình, lịch, kết quả, phong độ, số liệu cầu thủ và các lựa chọn đội. Tích hợp T054 và áp dụng quy tắc Match.minute của contracts/api.md.
- [X] T057 [US4] Triển khai `backend/src/main/java/vn/football/catalog/SearchRepository.java` và `backend/src/main/java/vn/football/catalog/SearchController.java` cho tìm kiếm ba loại đối tượng, giới hạn đầu vào, sắp xếp và phân trang theo hợp đồng. Trả đủ tham số để mở đúng hồ sơ.
- [X] T058 [P] [US4] Dựng `frontend/app/teams/[teamId]/page.js` cho đội hình, lịch, kết quả và phong độ. Liên kết trận và cầu thủ theo mùa, hiển thị đúng cỡ mẫu và trường hợp chưa có trận.
- [X] T059 [P] [US4] Dựng `frontend/app/players/[playerId]/page.js` cho số liệu, đội, vị trí, giải và mùa. Chuyển đội giữ đúng cầu thủ, cập nhật URL và số liệu cùng lúc.
- [X] T060 [P] [US4] Dựng `frontend/app/search/page.js` cho tìm kiếm có phân trang, phân biệt kết quả cùng tên theo loại, vị trí, đội và mùa. Giữ truy vấn khi quay lại.
- [X] T061 [US4] Thêm lối tìm kiếm trong `frontend/app/layout.js` và liên kết đội từ `frontend/components/StandingsTable.jsx`. Chạy T006 và T050–T052, kiểm tra cả luồng bảng → đội → trận → quay lại và chuyển đội trên hồ sơ.

**Điểm kiểm tra** — Các tuyến tìm kiếm, đội, cầu thủ hoạt động từ đường dẫn trực
tiếp và liên kết trong ba câu chuyện trước.

**Kết quả T061** — Migration V7 và T006 đạt trên PostgreSQL 19.0. T050–T052
đạt với mẫu 6, 3 và 0 trận, phong độ 3 thắng, 1 hòa, 1 thua, hai cầu thủ
trùng tên và chuyển đội từ 3 sang 2 bàn. Playwright xác nhận quay lại trang
tìm kiếm và vị trí trận trên hồ sơ đội. Đối chiếu 10 cặp giải và mùa cùng
đo thời gian với người dùng thuộc T062, T066 và T067.

## Phase 7: Polish & Cross-Cutting Concerns — Nghiệm thu bản đầu

**Mục tiêu** — Xác minh vận hành, độ phủ và kết quả sử dụng trên cả bốn hành trình.

- [ ] T062 Tiếp tục qua T166 sau khi có đủ bộ nhập theo `specs/001-track-football/quickstart.md`. Đối chiếu đủ trang lịch, bảng, chi tiết, hồ sơ và đội hình của 10 cặp Highlightly. Dùng đường dẫn báo cáo tương ứng Docker hoặc local.
- [X] T063 [P] Hoàn thiện điều hướng bàn phím, thông báo tỷ số cho trình đọc màn hình, tiêu điểm, trạng thái tải, lỗi và bố cục điện thoại trong `frontend/app/globals.css`, `frontend/components/DataState.jsx` và `frontend/components/MatchCard.jsx`. Kiểm tra bốn hành trình theo contracts/ui.md.
- [X] T064 [P] Trong `backend/src/test/java/vn/football/ingestion/RecoveryIT.java`, kiểm tra đồng bộ nhiều trang bị gián đoạn và chạy lại, nguồn từ chối quyền, giới hạn lượt, mất kết nối và tiếp quản lần nhập hết hạn. Xác nhận dữ liệu thật tách khỏi demo và nhật ký không chứa khóa.
- [X] T065 Chạy toàn bộ Maven verify, Vitest, bản dựng Next.js và Playwright Chromium theo `specs/001-track-football/quickstart.md`. Kiểm tra khởi động từ môi trường sạch và chạy lại trên volume đã có dữ liệu. Cập nhật lệnh trong hướng dẫn nếu khác thực tế.
- [ ] T066 Sau T062 và T065, chạy hồ sơ real theo `specs/001-track-football/quickstart.md`. Đối chiếu trên giao diện từng cặp với báo cáo đúng runId của T166 theo chế độ chạy cho lịch, kết quả, bảng chính thức, diễn biến và hai số sút trúng đích và tổng sút nếu có trên cùng trận, số lần ra sân và bàn của cùng cầu thủ. Kiểm tra Match.minute ở REAL. Với SC-002, đối chiếu lịch và kết quả với nguồn thật trước và sau mô phỏng, xác minh mọi thay đổi có nguồn gốc thật. Ghi sai lệch và kiểm tra lại sau đồng bộ.
- [ ] T067 Đo SC-001, SC-004 và SC-006 với 10 người trên bộ mẫu cố định theo `specs/001-track-football/quickstart.md`. Với từng tiêu chí SC-001 đến SC-006, ghi các phần áp dụng vào `specs/001-track-football/acceptance.md` gồm kết quả tự động, thời gian và số người đạt, bằng chứng thật từ T066. Đối chiếu năm nguyên tắc trước khi kết luận đạt.

**Điều kiện hoàn thành** — Có kết quả tự động và đối chiếu dữ liệu thật cho 10 cặp.
SC-001 đạt ít nhất 9/10 người trong 30 giây. SC-004 và SC-006 đạt ít nhất 8/10
trong một và hai phút tương ứng. SC-002, SC-003, SC-005 đạt mọi trường hợp ở
quickstart.md. Khi thiếu quyền nguồn, giữ mở T062 và các bước nghiệm thu phụ thuộc.

## Dependencies & Execution Order

Sơ đồ này mô tả bản đầu. Với đợt thay nguồn, dùng [thứ tự Highlightly](#highlightly).

```mermaid
flowchart TD
    A["Khởi tạo T001–T005"] --> B["Nền tảng T006–T019"]
    B --> C["US1 · Lịch và mô phỏng"]
    F --> G["T062 qua T166 · Kiểm tra quyền và độ phủ"]
    C --> D["US2 · Chi tiết trận"]
    C --> E["US3 · Bảng xếp hạng"]
    D --> F["US4 · Tìm kiếm và hồ sơ"]
    E --> F
    F --> H["T063–T065 · Kiểm tra toàn hệ thống"]
    H --> I["T066 · Đối chiếu nguồn thật"]
    G --> I
    H --> J["T067 · Đo với người dùng trên bộ mẫu"]
    J --> K["T067 · Tổng hợp nghiệm thu"]
    I --> K
```

- **Khởi tạo** — T001–T003 độc lập. Sau khi có cấu trúc dự án, chạy T004 cùng T005.
- **Nền tảng** — Viết T006–T008 trước. Có thể soạn T009–T014 ở các tệp riêng,
  áp dụng migration theo số phiên bản. T015 dùng T009–T012. T016 và T017 dùng
  T012, T017 cần thêm T013 và T015. Xác nhận T018–T019 trước khi chạy các câu chuyện.
- **Dữ liệu thật** — T144 thăm dò sớm. T062 dùng kết quả T166 sau các bộ nhập.
  Kiểm tra lại khi đổi phiên bản trước T066. Giữ khóa trong tiến trình Java.
- **Luồng P2** — US2 và US3 cùng dựa trên US1. Khi làm song song, ghép lần lượt
  T040 rồi T048 vì cùng sửa trang lịch. Chạy Flyway theo thứ tự V1 đến V7 trên
  cơ sở dữ liệu tích hợp. Nếu làm US3 riêng, dùng cơ sở dữ liệu thử tạm cho nhánh đó.
- **Tích hợp** — US4 dùng định danh từ US2 và liên kết bảng từ US3. Chỉ hoàn tất
  T061 sau khi các trang đích đã sẵn sàng. T063 và T064 độc lập. T065 cần cả hai.
  T066 cần quyền dữ liệu thật. T067 có thể đo bằng mẫu sau T065, chỉ kết luận đạt
  toàn bộ bản đầu khi có đủ bằng chứng đối chiếu từ T066.

## Parallel Examples

| Câu chuyện | Kiểm thử có thể viết cùng lúc | Triển khai có thể làm cùng lúc sau khi viết kiểm thử |
|---|---|---|
| US1 | T020, T021, T022, T023 | T024 nhập lịch, T025 soạn kịch bản, T026 dựng thẻ trận |
| US2 | T033, T034 | T035 và T036 soạn hai migration riêng, T037 dựng giao diện |
| US3 | T042, T043 | T044 soạn migration, T045 dựng bảng từ hợp đồng |
| US4 | T050, T051, T052 | T053 và T054 độc lập. Sau T056–T057, làm đồng thời T058, T059, T060 |

## Implementation Strategy

1. **Mốc chạy thử** — Hoàn thành Phase 1–3, chạy demo từ lịch đến mô phỏng.
   Xác minh đồng hồ và đính chính trước khi tích hợp phần phân tích.
2. **Bản đầu** — Ghép US2 và US3, hoàn thiện US4, chạy lại luồng trước sau mỗi lần
   tích hợp. Lưu kết quả nghiệm thu theo Phase 7.
3. **Đợt sau** — US5 (P3) gồm FR-013, phần yêu thích của FR-005 và SC-007.
   Khi mở đợt này, lập danh sách riêng cho lưu đội và trận theo thiết bị, lọc
   theo ngày và loại trùng. Kiểm tra bằng cách lưu cả đội lẫn trận, mở lại,
   bỏ lưu trận rồi bỏ lưu đội. US5 phụ thuộc định danh của US1 và US4.

**Kết quả Phase 7 ngày 28/12/2026** — T063–T065 đạt 84/84 kiểm thử và build.
T062 có 0/10 cặp qua bước bảng xếp hạng do `PLAN_RESTRICTION`. Chưa chạy
T066. T067 đã có [biên bản và phiếu đo](acceptance.md), chưa có kết quả 10 người.

## Đối chiếu các lần rà soát cũ

Các dòng T068–T103 giữ nguyên hiện trạng tại lần rà soát. Dùng một lần
kiểm chứng cho mỗi nhóm dưới đây, không tạo thêm lần thực thi theo từng
mã cũ. Chỉ đánh dấu khi có bằng chứng cho mọi điều kiện của dòng đó.

| Nhóm còn mở | Bằng chứng hiện có và đầu việc xác nhận |
|---|---|
| T068, T069 | [RecoveryIT và giới hạn nguồn](acceptance.md) xác nhận một phần. T137, T143, T166 và T167 kiểm tra lại DB, lỗi và quyền nguồn mới. |
| T072, T081, T087, T096, T100 | T104–T107 và T126 đã xử lý các lỗi chi tiết. Dùng T150–T153 và đối chiếu thật T169. |
| T073, T082, T088, T097, T101 | T127 đã xử lý vòng trụ hạng. Dùng T154–T156 và bảng thật T169. |
| T074, T083, T089, T098, T102 | T113 đã bổ sung hành trình hồ sơ. Dùng T157–T161 và hồ sơ thật T169. |
| T075, T084, T090, T099, T103 | T166 thay lần chạy T062, T169 bao quát T066 và T120. T121 ghi phần đo T067 riêng. Tổng hợp một lần ở [acceptance.md](acceptance.md). |

## Phase 8: Convergence

Đối chiếu sau Phase 1. Các mục dưới đây tổng hợp phần còn thiếu của bản đầu.
Thực hiện công việc tại các task gốc theo thứ tự phụ thuộc ở trên. Khi kiểm tra
lại, dùng bằng chứng từ các task đó để xác nhận từng mục, tránh làm lại cùng
một phần chức năng. US5 thuộc đợt P3.

- [ ] T068 F1 · CRITICAL — Hoàn tất T006–T011 và T015, kiểm tra các migration nền tảng ở `backend/src/main/resources/db/migration/` trên PostgreSQL 19. Xác nhận nhập lại, tiếp quản sau hết hạn và lỗi giữa trang vẫn giữ đúng bản công bố theo nguyên tắc I per T006–T011, T015 (missing)
- [ ] T069 F2 · CRITICAL — Hoàn tất bộ nhập, lệnh coverage, danh mục giải và lịch đồng bộ trong `backend/src/main/java/vn/football/ingestion/` cùng API và xử lý lỗi dùng chung. Xác nhận demo chạy độc lập, coverage phát hiện thiếu quyền và giữ khóa ở backend per T008, T012–T019 (partial)
- [X] T070 F3 · CRITICAL — Kết nối `frontend/app/page.js` với GET /matches, kiểm tra ngày biên, múi giờ, lọc giải, lịch trống, ngoài phạm vi và lỗi tải qua T020, T023–T024, T026–T029 per FR-001, FR-002, SC-001 (partial)
- [X] T071 F4 · CRITICAL — Hoàn thiện luồng mô phỏng từ `backend/src/main/resources/scenarios/goal-review.json` đến danh sách và chi tiết. Kiểm chứng từng bản trong 20 cập nhật, hủy bàn, mất mạng, giây 120/121 và chạy lại bằng demo ở T032 per T021–T023, T025, T028–T032, FR-003, FR-004, SC-002, SC-003 (missing)
- [ ] T072 F5 · HIGH — Hoàn tất T033–T041 và kiểm tra `frontend/components/MatchDetail.jsx` trên dữ liệu thật và mô phỏng, gồm thứ tự sự kiện, luân lưu, phân biệt 0 với thiếu dữ liệu và quay lại danh sách per FR-005–FR-007, SC-004 (missing)
- [ ] T073 F6 · HIGH — Hoàn tất T042–T049, xác nhận `frontend/components/StandingsTable.jsx` phản ánh đúng thứ tự chính thức, trừ điểm, đổi mùa và chuyển bảng bằng mẫu riêng per FR-008, SC-005 (missing)
- [ ] T074 F7 · HIGH — Hoàn tất T050–T061 và kiểm tra từ `frontend/app/search/page.js` đến hồ sơ, chuyển đội, quay lại trận và đối chiếu phong độ theo đúng giải và mùa per FR-009–FR-012, SC-006 (missing)
- [ ] T075 F8 · HIGH — Hoàn tất T062–T067. Tổng hợp bằng chứng kiểm thử tự động, đối chiếu nguồn thật cho 10 cặp giải và mùa, cách ly mô phỏng ở T066 và kết quả đo với 10 người trong `specs/001-track-football/acceptance.md` per SC-001–SC-006 (partial)

## Phase 9: Convergence

- [X] T076 F9 · CRITICAL — Sửa CoverageRunner.inspect để chỉ nhận trận có hai mã đội dương khác nhau, đủ hai chỉ số sút của từng đội và diễn biến có loại, phút hợp lệ. Bổ sung CoverageTest cho hai mã trùng, thiếu một đội, sự kiện rỗng và số sút bằng 0. Xác nhận không thể dùng số liệu một đội cho cả hai bên per Constitution I, III, T008, T016, FR-007 (contradicts)
- [X] T077 F10 · CRITICAL — Kiểm chứng T020, T023–T024, T026–T029 và T070 từ GET /matches đến frontend/app/page.js sau T079. Đối chiếu lịch hai mùa, lọc giải, ngày qua nửa đêm, đổi lịch, ngày trống, ngoài phạm vi và lỗi tải per US1/AC1, US1/AC7, FR-001, FR-002 (partial)
- [X] T078 F11 · CRITICAL — Hoàn tất và kiểm tra T071 qua T021–T023, T025, T028–T032. Mở mô phỏng từ lịch trống, đối chiếu danh sách và chi tiết qua 20 cập nhật, lọc trận, hủy bàn, tin cũ, mất mạng, giây 120/121 và chạy lại per US1/AC2–AC6, FR-003, FR-004, SC-002, SC-003 (missing)
- [X] T079 F12 · HIGH — Sửa Competition.seasons để yêu cầu đúng năm bắt đầu mùa liền trước cho năm giải. Thêm CoverageTest và ImportIT với mùa 2026 và 2024 nhưng thiếu 2025. Xác nhận coverage báo thiếu mùa, danh mục giữ bản công bố trước và đánh dấu cũ per FR-001, T017, T069 (contradicts)
- [X] T080 F13 · HIGH — Kiểm tra ngày thi đấu hợp lệ của trận đối chiếu trong CoverageRunner và bổ sung ngày cho mẫu đạt ở provider/coverage.json. Ghi rõ trường thiếu theo giải và mùa trong coverage-report.json, phân biệt thiếu lịch, kết quả, diễn biến, từng chỉ số sút theo đội và số liệu cầu thủ. Kiểm tra lý do cụ thể bằng CoverageTest per plan: Luồng xử lý 3, T008, T016, T069 (partial)
- [ ] T081 F14 · HIGH — Xác minh T033–T041 và T072 trên chi tiết trận thật và mô phỏng. Đối chiếu thứ tự sự kiện, tỷ số luân lưu, hai cột thống kê, giá trị 0 và thiếu, bộ lọc và vị trí khi quay lại per US2/AC1–AC3, FR-005–FR-007, SC-004 (missing)
- [ ] T082 F15 · HIGH — Xác minh T042–T049 và T073 từ bộ nhập đến StandingsTable.jsx với thứ tự chính thức, bằng điểm, trừ điểm, đổi mùa và bảng, thời điểm cập nhật và giai đoạn không có bảng per US3/AC1–AC3, FR-008, SC-005 (missing)
- [ ] T083 F16 · HIGH — Xác minh T050–T061 và T074 qua tìm tên một phần, trùng tên, chuyển đội, điều hướng giữa hồ sơ và trận, phong độ theo giải và mùa cho 0, 3 và 6 trận hoàn tất per US4/AC1–AC5, FR-009–FR-012, SC-006 (missing)
- [ ] T084 F17 · HIGH — Sau T076, T079 và T080, chạy lại T062 khi có quyền nguồn. Chỉ xác nhận T075 khi có bằng chứng 10/10 cặp giải và mùa, kiểm thử T063–T065, đối chiếu thật trước và sau mô phỏng T066 và đo với 10 người T067 trong acceptance.md per T062–T067, SC-001–SC-006 (partial)

## Phase 10: Convergence

- [X] T085 F18 · CRITICAL — Hoàn tất T077 qua T020, T023–T024, T026–T029. Xác nhận GET /matches và frontend/app/page.js trả đúng nhóm giải, thứ tự giờ, kết quả, ngày biên, trận qua nửa đêm, đổi lịch, ngày trống, ngoài phạm vi và thử lại khi lỗi per FR-001, FR-002, US1/AC1, US1/AC7 (partial)
- [X] T086 F19 · CRITICAL — Hoàn tất T078 qua T021–T023, T025, T028–T032. Kiểm tra mở mô phỏng từ lịch trống, lọc trận, đồng bộ 20/20 thay đổi trong 30 giây, hủy bàn, bỏ bản cũ, mất mạng, giây 120/121 và chạy lại độc lập per FR-002–004, US1/AC2–AC6, SC-002, SC-003 (missing)
- [ ] T087 F20 · HIGH — Hoàn tất T081 qua T033–T041. Đối chiếu chi tiết trận với danh sách, thứ tự diễn biến, tỷ số luân lưu, thống kê từng bên, số 0 và dữ liệu thiếu. Kiểm tra quay lại đúng bộ lọc và vị trí per FR-005–007, US2/AC1–AC3, SC-004 (missing)
- [ ] T088 F21 · HIGH — Hoàn tất T082 qua T042–T049. Kiểm tra thứ tự chính thức khi bằng điểm, trừ điểm, đổi mùa và bảng, mốc cập nhật và giai đoạn không có bảng xếp hạng per FR-008, US3/AC1–AC3, SC-005 (missing)
- [ ] T089 F22 · HIGH — Hoàn tất T083 qua T050–T061. Kiểm tra tìm theo một phần tên, phân biệt trùng tên, hồ sơ cầu thủ chuyển đội, điều hướng và phong độ đúng giải, mùa với 0, 3 và 6 trận hoàn tất per FR-009–012, US4/AC1–AC5, SC-006 (missing)
- [ ] T090 F23 · HIGH — Hoàn tất T084 qua T062–T067. Khi có quyền nguồn, xác minh 10/10 cặp giải và mùa. Ghi kết quả kiểm thử tự động, đối chiếu dữ liệu thật trước và sau mô phỏng và kết quả thử với 10 người vào specs/001-track-football/acceptance.md per SC-001–006 (partial)

## Phase 11: Convergence

- [X] T091 F24 · CRITICAL — Sửa frontend/app/simulations/layout.js để lỗi của truy vấn cũ không hủy truy vấn mới, bật lại cảnh báo hoặc kết thúc phiên đã phục hồi. Trong simulation.spec.js, giữ một phản hồi, nhận bản mới rồi cho yêu cầu cũ thất bại. Kiểm tra tỷ số, diễn biến, mốc xác nhận, cảnh báo và lần cập nhật kế tiếp trên cả hai màn hình. Vẫn báo ngay khi thiết bị mất mạng per Constitution II, FR-003, FR-004, SC-003, T030 (contradicts)
- [X] T092 F25 · CRITICAL — Khôi phục đúng vị trí khi quay về bằng liên kết “Danh sách trận” trong frontend/app/simulations/[matchId]/page.js và nút quay lại của trình duyệt. Kiểm tra ở màn hình thấp có cuộn, giữ bộ lọc, phiên và thời gian đã chạy, về đầu danh sách nếu trận rời bộ lọc. Tránh dùng vị trí của phiên cũ khi chạy lại per Constitution IV, FR-005, T014, T031 (partial)
- [X] T093 F26 · HIGH — Ngăn FixtureImporter.java công bố luân lưu cho trận chưa đá hoặc hoãn. Mở rộng ScheduleIT.java với mẫu PST và TBD đang chứa penalty 4–3, kiểm tra API và MatchCard.jsx không hiện luân lưu ở hai trạng thái này. Khi chuyển thành PEN vẫn giữ 1–1 và luân lưu 4–3 riêng per FR-002, FR-006, T024, T026 (contradicts)
- [X] T094 F27 · HIGH — Phối hợp CatalogImporter.java và ScheduleRepository.java để lịch đã công bố của mùa còn trong phạm vi vẫn đọc được nếu lần nhập mùa mới thất bại. Thêm ScheduleIT cho chuyển mùa, lỗi và phục hồi, có và không lọc giải. Kiểm tra stale và mốc xác nhận cũ, 503 khi chưa có bản dùng được và không trả 200 rỗng cho phần chưa đồng bộ per plan: Luồng xử lý 1–2, FR-001, T017, T024, T027 (partial)
- [X] T095 F28 · HIGH — Mở rộng frontend/tests/e2e/simulation.spec.js để sau “Chạy lại” thực sự phát tiếp đến hết kịch bản. So sánh trạng thái đầu, thứ tự sự kiện, hủy bàn ở bản 8, tỷ số và nhãn hai lượt trên danh sách và chi tiết. Giữ phép đo riêng từng bản và đối chiếu lịch mẫu trước, sau per US1/AC6, SC-002, T023, T032 (partial)
- [ ] T096 F29 · HIGH — Hoàn tất T033–T041 và T087, dùng chung MatchDetail.jsx cho trận thật và mô phỏng. Kiểm tra phút bù giờ, hủy bàn, luân lưu, hai cột số liệu, phân biệt 0 với thiếu và quay lại đúng ngữ cảnh sau T092–T093 per FR-005–007, US2/AC1–AC3, SC-004 (partial)
- [ ] T097 F30 · HIGH — Hoàn tất T042–T049 và T088, kiểm chứng bảng xếp hạng theo giải, mùa và bảng, thứ tự chính thức, trừ điểm, mốc cập nhật và giai đoạn không có bảng per FR-008, US3/AC1–AC3, SC-005 (missing)
- [ ] T098 F31 · HIGH — Hoàn tất T050–T061 và T089, kiểm tra tìm tên một phần, trùng tên, hồ sơ chuyển đội, điều hướng và phong độ theo giải, mùa với 0, 3 và 6 trận hoàn tất per FR-009–012, US4/AC1–AC5, SC-006 (missing)
- [ ] T099 F32 · HIGH — Hoàn tất T062–T067 và T090 khi có quyền nguồn và các luồng P1–P2. Ghi bằng chứng 10/10 cặp giải và mùa, lịch và kết quả thật trước và sau mô phỏng, kiểm thử tự động và kết quả thử với 10 người vào specs/001-track-football/acceptance.md per SC-001–006 (partial)

## Phase 12: Convergence

- [ ] T100 F33 · HIGH — Đối chiếu T096 sau T033–T041. Kiểm tra chi tiết trận thật và mô phỏng dùng chung MatchDetail.jsx, sự kiện bù giờ và hủy bàn, luân lưu riêng, thống kê đúng đội, 0 và thiếu dữ liệu. Chạy lại kiểm thử điều hướng và phát lại của T091–T095 per FR-005–007, US2/AC1–AC3, SC-004 (partial)
- [ ] T101 F34 · HIGH — Đối chiếu T097 sau T042–T049. Xác minh thời điểm cập nhật, thứ tự chính thức khi bằng điểm và trừ điểm, đổi mùa, chuyển bảng và giai đoạn không có bảng xếp hạng per FR-008, US3/AC1–AC3, SC-005 (missing)
- [ ] T102 F35 · HIGH — Đối chiếu T098 sau T050–T061. Xác minh tìm kiếm, phân biệt tên trùng, hồ sơ chuyển đội, điều hướng và phong độ đúng giải và mùa với 0, 3 và 6 trận hoàn tất per FR-009–012, US4/AC1–AC5, SC-006 (missing)
- [ ] T103 F36 · HIGH — Đối chiếu T099 qua T062–T067. Khi có quyền nguồn, xác minh 10/10 cặp giải và mùa, đối chiếu lịch và kết quả thật trước và sau mô phỏng. Tổng hợp bằng chứng kiểm thử và kết quả thử với 10 người vào specs/001-track-football/acceptance.md per SC-001–006 (partial)


## Phase 13: Convergence

Rà soát Phase 1–6 ngày 2026-12-28. Các task dưới đây bổ sung cho T001–T061 và các lần đối chiếu trước. T062–T067 vẫn phụ trách nghiệm thu bản đầu.

- [X] T104 F37 · CRITICAL — Ngăn FixtureImporter.java đổi đội, giải hoặc mùa của trận đã có chi tiết mà vẫn giữ diễn biến, thống kê và publication cũ. Kiểm tra cả cập nhật fixture trong trường hợp trigger V5 không chạy. Trong MatchDetailIT.java, nhập trận A–B rồi sửa thành A–C, xác nhận không gán sự kiện của B cho C trong MatchDetail.jsx, kể cả khi lần nhập chi tiết mới thất bại per Constitution I, T024, T036–T039, FR-006–007 (contradicts)
- [X] T105 F38 · CRITICAL — Đồng nhất kiểm tra sự kiện giữa CoverageRunner.inspectFixtures và MatchDetailImporter.Fixture.team. Sửa mẫu đạt trong provider/coverage.json đang thiếu team.id. Thêm CoverageTest từ chối sự kiện thiếu đội hoặc đội ngoài trận, ghi lý do theo giải và mùa, thử tiếp trận hợp lệ khác nếu có per Constitution I, T008, T016, T076, FR-006–007 (contradicts)
- [X] T106 F39 · CRITICAL — Đồng nhất demo/details.sql và demo/players.sql. Cầu thủ 104 tham gia thay người cho Hải Phòng và 105 có bàn bị hủy cho Hà Nội nhưng hồ sơ chỉ có ở giải mẫu Nam. Đối chiếu cả người liên quan theo đội và mùa trong CatalogIT.java, chạy nạp lại trên cơ sở demo đã có dữ liệu và giữ ca chuyển đội của 101 per Constitution I, T018, T038, T055, FR-006, FR-012 (contradicts)
- [X] T107 F40 · CRITICAL — Kiểm tra tỷ số cuối trong FixtureImporter.java trước khi công bố. Với PEN có tỷ số 1–1 nhưng thiếu cặp luân lưu hoặc luân lưu còn hòa, giữ bản hợp lệ trước và báo lỗi nguồn. Ngăn ProfileRepository và FormService âm thầm bỏ trận thiếu tỷ số rồi lấy trận thứ sáu thay thế. Thử PEN thiếu, PEN hợp lệ và FINISHED thiếu bàn trong ScheduleIT, CatalogIT và FormTest per Constitution III, FR-002, FR-006, FR-011, T024, T054–T056 (contradicts)
- [X] T108 F41 · CRITICAL — Giữ ngữ cảnh từ StandingsTable.jsx qua trang đội và các liên kết phong độ trong app/teams/[teamId]/page.js. Mang theo đúng giải, mùa, stageId và khôi phục vị trí cho cả liên kết trở về và nút Back. Mở bảng B, chọn đội rồi quay về bằng liên kết giải, kiểm tra vẫn là bảng B. Kiểm tra riêng trở về từ trận trong dải phong độ và từ cầu thủ trong đội hình bằng profiles.spec.js per Constitution IV, FR-005, T048, T052, T058–T061 (contradicts)
- [X] T109 F42 · HIGH — Sửa SyncScheduler.java và PlayerImporter.java để công việc đã hoàn tất theo giải và mùa không tiêu hết ngân sách ở mỗi lần chạy lại trước khi đến các phạm vi còn thiếu. Tách lỗi dữ liệu cục bộ khỏi lỗi quyền hoặc hết lượt toàn nguồn. Trong SyncSchedulerTest và ImportIT mô phỏng nhiều chu kỳ với ngân sách đủ cho từng phạm vi nhưng thiếu cho toàn đợt, xác nhận tiến tới mùa trước và chi tiết trận, không vượt hạn mức hoặc công bố dở dang per plan luồng xử lý 2, T019, T038, T046, T055 (partial)
- [X] T110 F43 · HIGH — Kiểm tra số dòng thực nhận so với results khi có trên từng trang trong PlayerImporter.java trước khi thay player_season_team. Trong CatalogIT.java thử trang cuối báo hai dòng nhưng chỉ trả một, xác nhận vẫn đọc được cả đội hình cũ với stale=true, sau đó nhập đủ hai trang và xác nhận phục hồi per T015, T055–T056, FR-010, FR-012 (partial)
- [X] T111 F44 · HIGH — Điều chỉnh SearchRepository.java và ProfileSources.java để khi chuyển mùa mà một phạm vi players chưa có publication, vẫn tra được giải, đội và hồ sơ đã công bố ở các mùa còn hợp lệ. Báo rõ phạm vi thiếu, tránh trả rỗng như đã đủ nguồn. Kiểm tra CatalogIT.java với một mùa thiếu, một mùa có dữ liệu và trường hợp chưa có danh mục trả 503 per FR-009, T014, T057, T094, plan luồng xử lý 2 (partial)
- [X] T112 F45 · HIGH — Đối soát danh sách tham dự sau khi xác nhận đầy đủ phản hồi teams trong CatalogImporter.java. Hiện participation chỉ thêm nên StandingsImporter.save từ chối bảng đầy đủ khi nguồn thay một đội. Kiểm tra cập nhật A–B thành A–C trong cùng mùa, bảo toàn khóa ngoại và bản cũ khi lỗi, xác nhận bảng mới và tìm kiếm theo đúng danh sách sau đồng bộ bằng ImportIT và StandingsIT per T017, T046–T047, T057, FR-008–009 (partial)
- [X] T113 F46 · HIGH — Bổ sung profiles.spec.js cho US4/AC4 và AC5. Từ bảng mở đội rồi chọn đúng trận sắp tới có giờ, đối chiếu hai đội, giải và giờ trên chi tiết. Tìm chuỗi chữ thường chung cho giải và đội, kiểm tra nhãn và mở cả hai đích đúng mùa. Giữ ca hiện tại mở kết quả cuối danh sách và quay về vị trí cũ per T052, T061, T102, US4/AC4–AC5 (partial)

**Kiểm chứng ngày 2026-12-28** — Maven verify đạt 35 kiểm thử đơn vị và 8 tích hợp
trên PostgreSQL 19.0. Migration V8 chạy từ trống và trên football_demo đã có V7.
Build Next.js thành công, Vitest đạt 11/11 và Playwright Chromium đạt 25/25.
Các ca về hạn mức, lỗi nguồn, đổi đội và thiếu trang dùng phản hồi cố định.
Đối chiếu dữ liệu thật và thử với người dùng vẫn thuộc T062, T066 và T067.


## Phase 14: Convergence

- [X] T114 F47 · CRITICAL — Kiểm tra tập đội đang tham dự trong StandingsImporter.java và ImportPublisher.java ngay cả khi phản hồi trùng bản đã công bố. Trong StandingsIT, đổi A–B thành A–C rồi gửi lại nguyên bảng A–B. Giữ bản hợp lệ cũ với cảnh báo, không nâng confirmed_at, sau đó nhận đúng bảng A–C và kiểm tra liên kết hồ sơ per Constitution I, T112, FR-008 (contradicts)
- [X] T115 F48 · CRITICAL — Kiểm tra định danh trận trong toàn bộ phản hồi trước khi ghi ở FixtureImporter.java. Trong ScheduleIT, gửi hai dòng cùng fixture.id nhưng khác đội hoặc tỷ số, xác nhận lần nhập lỗi không ghi đè hoặc công bố một phần, giữ bản trước và vẫn nhận đính chính hợp lệ ở lần sau per Constitution I, T025, T104, FR-001 (contradicts)
- [X] T116 F49 · HIGH — Đồng bộ kiểm tra mẫu trong CoverageRunner.java với StandingsImporter.java, PlayerImporter.java và FixtureImporter.java. Sửa provider/coverage.json để mẫu đạt có thể nhập thật. Trong CoverageTest kiểm tra thiếu tên cầu thủ, thiếu cột thắng/hòa/thua và bàn thắng/bại, trận PEN thiếu luân lưu. Đối chiếu tỷ số chính và luân lưu riêng trên mẫu hợp lệ per T016, T062, T066, T107 (partial)
- [X] T117 F50 · HIGH — Điều chỉnh thứ tự thử lại trong PlayerImporter.java và SyncScheduler.java để một mùa lỗi dữ liệu cục bộ không chiếm hết lượt ở mọi chu kỳ. Trong ImportIT cho mùa đầu lỗi trang cuối, ngân sách chỉ đủ một mùa mỗi đợt, xác nhận mùa sau vẫn được công bố, mùa lỗi không công bố dở và hết hạn mức toàn nguồn vẫn dừng per T109, T055, plan luồng xử lý 2 (partial)
- [X] T118 F51 · HIGH — Xử lý thiếu nguồn cầu thủ riêng trong ProfileSources.java, ProfileRepository.java và frontend/app/teams/[teamId]/page.js. Kiểm thử tìm và mở đội khi đã có danh mục và lịch nhưng chưa có bản công bố cầu thủ. Hiện lịch, kết quả và phong độ đã xác nhận, ghi rõ đội hình chưa có dữ liệu và kiểm tra khi nguồn phục hồi per FR-009, FR-010, T111 (partial)
- [X] T119 F52 · HIGH — Truyền seasonId từ nhóm trận trong frontend/components/Schedule.jsx sang frontend/app/leagues/[leagueId]/page.js. Tách nhóm theo mùa nếu một giải có nhiều mùa trong ngày. Bổ sung Playwright mở bảng từ lịch mùa trước, kiểm tra đúng mùa và khi quay lại giữ ngày, bộ lọc, vị trí per FR-008, T048, US3 (partial)
- [ ] T120 F53 · HIGH — Dùng bằng chứng T166 cho T062, sau đó T169 cho T066 và SC-002, SC-005. Ghi ID, thời điểm từng cặp cùng lịch trước và sau mô phỏng vào `specs/001-track-football/acceptance.md`. Không dùng báo cáo thăm dò để nghiệm thu.
- [ ] T121 F54 · HIGH — Hoàn tất phần đo của T067 với 10 người trên bộ mẫu cố định, ghi thời gian và kết quả từng người trong specs/001-track-football/acceptance.md, tổng hợp số người đạt từng ngưỡng. Có thể đo độc lập với T120 và chỉ kết luận nghiệm thu toàn bộ sau khi có bằng chứng thật per T067, SC-001, SC-004, SC-006 (partial)

**Kiểm chứng T114–T119 ngày 28/12/2026** — Đã tái hiện lỗi trước khi sửa.
Maven verify đạt 45/45 kiểm thử đơn vị và 10/10 tích hợp trên PostgreSQL 19.0.
Next.js dựng thành công, Vitest đạt 11/11 và Playwright Chromium đạt 31/31.
Các ca nguồn dùng phản hồi cố định. T120 và T121 vẫn chờ đối chiếu nguồn thật
và kết quả đo của 10 người theo [biên bản nghiệm thu](acceptance.md).

## Phase 15: Convergence

- [X] T122 F55 · CRITICAL — Kiểm tra participation.active theo đúng mùa trong giao dịch công bố của FixtureImporter.java và PlayerImporter.java, kể cả khi ImportPublisher nhận lại cùng nội dung. Sau khi danh mục đổi A–B thành A–C, dùng ScheduleIT và ImportIT thử dữ liệu mới và bản lặp có B. Không xác nhận mới dữ liệu sai phạm vi, giữ bản lịch sử và mốc xác nhận cũ, cảnh báo khi lỗi rồi phục hồi với A–C per Constitution I, T024, T055, T112, FR-001, FR-012 (contradicts)
- [X] T123 F56 · HIGH — Xử lý bảng đã công bố còn chứa đội ngừng tham dự trong StandingsRepository.java và frontend/components/StandingsTable.jsx. Giữ thứ hạng và mốc xác nhận, báo rõ tình trạng khi danh mục đã thay đổi, tránh dẫn đến hồ sơ trả 400. Trong StandingsIT và Playwright kiểm tra ngay sau đổi A–B thành A–C, khi nhận lại A–B và khi có bảng A–C. Mở hồ sơ C đúng mùa qua liên kết thực tế per T114, FR-008, FR-010, US3/AC3 (partial)
- [X] T124 F57 · HIGH — Dùng chung kiểm tra cấu trúc, phân trang, số dòng và định danh toàn bộ phản hồi fixtures giữa CoverageRunner.java và FixtureImporter.java trước khi chọn trận mẫu. Bổ sung CoverageTest với dòng đầu đủ dữ liệu, dòng cuối trùng fixture.id, thiếu trang hoặc sai results. Báo lỗi đúng cặp giải và mùa, giữ khả năng chọn trận khác khi chỉ thiếu thống kê tùy trận per T016, T115, T116, plan luồng xử lý 3 (partial)
- [X] T125 F58 · HIGH — Phân biệt lần nhập cầu thủ bị ngắt vì hết lượt với lỗi dữ liệu cục bộ trong PlayerImporter.java, ImportPublisher.java và SyncScheduler.java. Bảo đảm phạm vi bị ngắt có cơ hội chạy đủ ở đợt sau. Trong ImportIT khởi động lại nhiều đợt với 5 giải, 2 trang mỗi giải và 9 lượt mỗi đợt. Xác nhận cả 5 giải cuối cùng được công bố, không vượt hạn mức, không công bố trang lẻ và giữ ca lỗi trang cuối của T117 per T055, T109, T117, plan luồng xử lý 2 (partial)
- [X] T126 F59 · HIGH — Xử lý đính chính tỷ số khi trận vẫn FINISHED và hai đội không đổi trong FixtureImporter.java, MatchDetailImporter.java và MatchDetailRepository.java. Ngăn diễn biến cũ được trình bày như đã xác nhận theo tỷ số mới, ưu tiên đồng bộ lại chi tiết và kiểm tra cả lần tải đang chạy. Trong MatchDetailIT thử đổi 1–0 thành 0–0, tải chi tiết lỗi rồi phục hồi với bàn bị hủy, đối chiếu lịch và chi tiết per T038, T039, T104, FR-006, US2/AC1 (partial)

**Kiểm chứng T122–T126 ngày 28/12/2026** — Các ca hồi quy đã tái hiện lỗi trên mã cũ.
Maven verify đạt 50/50 kiểm thử đơn vị và 10/10 tích hợp với PostgreSQL 19.0.
Migration V9 chạy từ trống và nâng cấp football_demo từ V8. Next.js dựng thành công,
Vitest đạt 11/11 và Playwright Chromium đạt 32/32. Tổng cộng 103/103.
Các ca đổi đội, hạn mức và đính chính dùng phản hồi cố định. Sau đính chính,
chi tiết trả 503 cho đến khi xác nhận lại dữ liệu phù hợp. T120 và T121 vẫn mở.

## Phase 16: Convergence

Đối chiếu Docker và API-Football Free ngày 28/12/2026. Mùa lịch sử dùng cho tra cứu riêng. T120 và T121 vẫn mở theo phạm vi nghiệm thu hiện hành.

- [X] T127 F60 · CRITICAL — Phân biệt Regular Season và Relegation Round trong CatalogImporter.java, FixtureImporter.java và StandingsImporter.java. Với Bundesliga và Ligue 1 năm bắt đầu 2024, API trả 308 trận, 19 đội trong mùa và 18 dòng bảng chính. Kiểm tra thành viên theo giai đoạn, giữ đội đá vòng trụ hạng trong lịch, không ép đội đó vào bảng chính. Thử bảng đủ 18, thiếu một đội chính, đổi đội, lọc giai đoạn và giữ các bảo vệ T114, T122–T123 per Constitution I, FR-001, FR-008, T024, T046 (contradicts)
- [X] T128 F61 · HIGH — Bổ sung cấu hình Compose riêng để chạy dịch vụ dữ liệu thật và kiểm tra nguồn với PostgreSQL football. Giữ demo mặc định trên football_demo và chỉ truyền API_FOOTBALL_KEY cho tiến trình backend cần dùng. Cập nhật quickstart.md, kiểm tra chuyển chế độ không mất volume, migration từ V8 lên V9, truy vấn qua Next.js và nhãn REAL, DEMO, SIMULATION per yêu cầu Docker, T003–T005, plan luồng 1–3 (partial)
- [X] T129 F62 · HIGH — Cho phép CoverageRunner ghi báo cáo ra thư mục cấu hình được và gắn thư mục có quyền ghi cho UID 10001 trong Docker. Chạy coverage một lần, kiểm tra đọc được báo cáo từ máy chủ cả khi thành công lẫn PLAN_RESTRICTION, giữ mã thoát đúng và không xuất khóa per T016, T062, T128 (partial)
- [X] T130 F63 · HIGH — Thêm lựa chọn dữ liệu lịch sử Free riêng cho Competition.java, CatalogImporter.java, CoverageRunner.java và lịch. Kiểm tra quyền trước khi chọn hai mùa hỗ trợ, thử 2023/24 và 2024/25 của cả năm giải. Cho mở ngày có trận, ghi rõ mùa lịch sử, tách phạm vi khỏi mùa hiện tại và không dùng lịch sử để đánh dấu đạt T120. Kiểm tra chuyển lại phạm vi chuẩn per yêu cầu Free, FR-001, T017, T029, T120 (partial)
- [X] T131 F64 · HIGH — Báo riêng quyền lịch, bảng, chi tiết và cầu thủ trong chế độ Free. Thử Premier League 2024/25 với trang 1 có 20 cầu thủ và trang 57 bị chặn. Cho nhập các phạm vi đã xác minh độc lập theo ngân sách ngày, giữ bản cầu thủ đầy đủ cũ hoặc báo thiếu, không công bố đội hình dở dang. Kiểm thử hết lượt, khởi động lại và xác nhận quy trình nghiệm thu chuẩn vẫn yêu cầu đủ trang per yêu cầu Free, T055, T118, T120, T125 (partial)
- [X] T132 F65 · HIGH — Tách kiểm tra sức khỏe dịch vụ trong compose.yaml khỏi dữ liệu /api/v1/leagues. Kiểm tra kết nối Next.js tới backend khi chưa có publication, giữ 503 cho tuyến nghiệp vụ chưa sẵn sàng, hiển thị lý do và thao tác thử lại. Kiểm thử Docker từ cơ sở dữ liệu trống, thiếu quyền mùa và sau khi nhập thành công per yêu cầu Docker, T004, T014, T029, T128 (partial)

**Kiểm chứng Phase 16 ngày 29/12/2026** — Maven verify 52 đơn vị và 10 tích hợp,
Vitest 11, Playwright Docker demo 32 và bộ tải Free 2, tổng 107/107. Chromium
kiểm tra thêm nút thử lại của Real khi chưa có danh mục và giao diện Free gồm
hai mùa, bảng chính, vòng trụ hạng, chi tiết trận và hồ sơ đội.
Docker Free có 3.512 trận, 10 bảng chính, 10 trận có 164 sự kiện và 20 dòng
thống kê đội. Premier League 2024/25 bị chặn trang cầu thủ 57/57. Kiểm tra
Real giới hạn 3 lượt để thử đường lỗi PLAN_RESTRICTION và QUOTA. Báo cáo
đạt được thử bằng nguồn cố định. T120 và T121 chưa nghiệm thu.
Xem [hướng dẫn Docker](quickstart.md).

<a id="highlightly"></a>

## Phase 17: Setup — Chuyển nguồn Real sang Highlightly

**Đầu vào** · [Kế hoạch](plan.md), [bằng chứng 29/12](research.md), [hợp đồng Highlightly](contracts/highlightly.md), [kiểm chứng](quickstart.md).
Dùng đường dẫn từ gốc repo. Viết kiểm thử trước phần triển khai tương ứng.
Giữ dữ liệu mô phỏng và Free riêng. Không dùng khóa thật trong CI.

- [X] T133 [P] Tạo bộ mẫu đã loại bí mật trong `backend/src/test/resources/provider/highlightly/` từ các phản hồi ở `backend/target/highlightly-check/` trước khi clean. Ghi xuất xứ, ID và trường thiếu vào `backend/src/test/resources/provider/highlightly/README.md`, phân biệt mẫu quan sát với mẫu giả lập lỗi.
- [X] T134 [P] Khai báo HIGHLIGHTLY_API_KEY rỗng ở `.env.example`, cấu hình secret backend cho Real và coverage trong `compose.real.yaml`, kiểm tra cấu hình chồng `compose.production.yaml`. Giữ đồng bộ tắt mặc định và API_FOOTBALL_KEY riêng cho trình tải `compose.free.yaml`. Truyền FOOTBALL_COVERAGE_RUN_ID cho backend Real qua `compose.real.yaml`. Thiếu UUID phải chặn khởi tạo đợt đồng bộ mới.
- [X] T135 [P] Lập danh mục 5 giải và hai mùa theo [research.md](research.md) trong `backend/src/main/resources/highlightly/seasons.json`. Ghi nguồn xác minh biên ngày, múi giờ và mùa hiện hành theo [data-model.md](data-model.md) cho bằng chứng mùa. Đánh dấu chưa xác minh nếu thiếu, không lấy ngày trận cuối làm mốc. Dùng cấu trúc leagueId, current, previous theo `specs/001-track-football/quickstart.md`.

## Phase 18: Foundational — Hợp đồng nguồn và định danh

**Điều kiện qua giai đoạn** · Chạy được probe bằng mẫu, ghi đúng lỗi cho từng cặp và giữ nguyên bản đọc khi thất bại. Kết quả nguồn thật thiếu không cản trở phát triển ngoại tuyến.

- [X] T136 [P] Viết `backend/src/test/java/vn/football/ingestion/HighlightlyClientTest.java` cho xác thực, chuyển hướng, timeout, HTTP 200 hạn chế gói, 400/401/403/429/5xx và 340 trận qua 4 trang. Thử lặp ID, trượt offset, trang rỗng sớm và đổi tổng theo [hợp đồng](contracts/highlightly.md).
- [X] T137 [P] Tạo `backend/src/test/java/vn/football/ingestion/ProviderMigrationIT.java` trên PostgreSQL 19 từ DB trống và V11 có yêu thích. Thử ID hai nguồn trùng số, đổi ngày, ánh xạ mơ hồ, tranh lượt cuối, khởi động lại và tiếp quản sau hết hạn. Tạo `backend/src/test/resources/provider/highlightly/active-batch.sql` dùng riêng sau migration trong DB thử, nạp đợt ACTIVE để T145–T161 đọc được mẫu trước khi triển khai T164. Xác minh không đóng gói mẫu vào Real.
- [X] T138 [P] Định nghĩa kiểu dữ liệu chuẩn và giao diện lịch, bảng, chi tiết, hồ sơ trong `backend/src/main/java/vn/football/ingestion/FootballSource.java`. Tách đường đọc `backend/src/main/java/vn/football/ingestion/ArchiveClient.java` và `backend/src/main/java/vn/football/ingestion/FootballClient.java` khỏi Real, giữ định dạng kho Free và Demo.
- [X] T139 Sau T137, thêm `backend/src/main/resources/db/migration/V12__provider_transition.sql` cho ánh xạ từng loại, bí danh, bằng chứng mùa, ngân sách, tiến độ, vùng tạm và đợt chuyển theo [data-model.md](data-model.md#chuyển-định-danh-real-sang-highlightly). Khởi tạo ánh xạ từ V11, giữ FK, cập nhật quyền tối thiểu ở `backend/src/main/resources/db/production/afterMigrate.sql`. Giữ khóa và tiến độ sync_cursor V8. Kiểm tra trigger hủy chi tiết theo nguồn hoạt động khi đổi ngữ cảnh. Theo [data-model.md](data-model.md#chuyển-định-danh-real-sang-highlightly) `league_source.provider`, `league_source.external_id`, `league_source.internal_id`, `league_source.evidence`, `league_source.verified_at`, `team_source.provider`, `team_source.external_id`, `team_source.internal_id`, `team_source.evidence`, `team_source.verified_at`, `player_source.provider`, `player_source.external_id`, `player_source.internal_id`, `player_source.evidence`, `player_source.verified_at`, `fixture_source.provider`, `fixture_source.external_id`, `fixture_source.internal_id`, `fixture_source.evidence`, `fixture_source.verified_at`.
- [X] T140 [P] Sau T139, triển khai `backend/src/main/java/vn/football/ingestion/RequestBudget.java` theo quy tắc ngân sách của [data-model.md](data-model.md). Trừ lượt trước mỗi yêu cầu kể cả thử lại, dùng chung giữa coverage và sync, xử lý cửa sổ trượt, header và 5 lượt dự phòng. Theo [data-model.md](data-model.md#chuyển-định-danh-real-sang-highlightly) `request_budget.provider`, `request_budget.quota_window`, `request_budget.used`, `request_budget.remaining`, `request_budget.retry_after`, `request_budget.request_times`.
- [X] T141 [P] Sau T139, tạo `backend/src/main/java/vn/football/ingestion/ProviderIdentity.java` để tra ID hai chiều theo loại và bằng chứng. Ghép trận bằng ngữ cảnh giải, mùa, vòng, hai đội và lịch sử giờ. Cách ly xung đột. Thay hằng nguồn ở `backend/src/main/java/vn/football/ingestion/ImportPublisher.java`, kiểm tra thế hệ và quyền ghi theo [data-model.md](data-model.md) `import_run.id`, `import_run.provider`, `import_run.scope`, `import_run.generation`, `import_run.started_at`, `import_run.lease_until`, `import_run.completed_at`, `import_run.status`, `import_run.page_cursor`, `import_run.error_code`.
- [X] T142 Sau T136, T138 và T140, triển khai `backend/src/main/java/vn/football/ingestion/HighlightlyClient.java` bằng RestClient theo [hợp đồng](contracts/highlightly.md). Kiểm tra JSON, phân trang, thời hạn, thử lại, che thông tin bí mật, không gọi /status và không tự chuyển về API-Football.
- [X] T143 Viết ca thiếu dữ liệu và ngắt giữa chừng trong `backend/src/test/java/vn/football/ingestion/HighlightlyProbeTest.java`. Tạo `backend/src/main/java/vn/football/ingestion/HighlightlyProbe.java` cho hồ sơ probe theo [hợp đồng](contracts/highlightly.md). Chỉ ghi probe-report.json, không cấp quyền đồng bộ. Tách coverage Real cũ, giữ kiểm tra Free.
- [X] T144 Chạy riêng probe theo `specs/001-track-football/quickstart.md`. Ghi vào `specs/001-track-football/acceptance.md` từng cặp, biên mùa, ID trận có diễn biến và hai tổng sút trực tiếp cùng số trúng đích, URL đăng ký và bổ sung của ban tổ chức từng giải, ID đội và hồ sơ. Nếu thiếu, ghi MISSING hoặc NOT_CHECKED theo lý do, dừng chuyển nguồn và chỉ tiếp tục khảo sát hoặc thử ngoại tuyến. Hoàn tất khảo sát không đồng nghĩa đạt T166.

## Phase 19: US1 — Lịch, kết quả và cách ly mô phỏng (P1, MVP)

**Mục tiêu và kiểm tra độc lập** · FR-001–005, SC-001–003. Trên DB thử nghiệm, chọn ngày qua nửa đêm, lọc hai giải, đối chiếu kết quả, chạy lại mô phỏng từ ngày trống. Danh sách thật giữ nguyên sau đính chính mô phỏng.

- [X] T145 [P] [US1] Tạo `backend/src/test/java/vn/football/matches/HighlightlyScheduleIT.java` với mùa thiếu biên, giải có play-off, đổi ngày, hoãn, hủy, luân lưu, hai trang chồng nhau và dữ liệu cũ đến sau. Kiểm tra ID, thời gian và stale theo [API](contracts/api.md). Thử ngày xác nhận trống, ngày tương lai chưa xác nhận và truy vấn nhiều giải có mức xác nhận khác nhau trên mẫu ACTIVE của T137.
- [X] T146 [P] [US1] Bổ sung `frontend/tests/e2e/schedule.spec.js` và `frontend/tests/e2e/simulation.spec.js` cho bộ mẫu Highlightly theo [UI](contracts/ui.md). Đo 20 cập nhật, thử mất kết nối, quá hạn 120 giây, chạy lại và phát lại bản cũ sau hủy bàn. Kiểm tra thông báo lịch chưa xác nhận, mở mô phỏng và thử lại khi thiếu lịch một giải.
- [X] T147 [US1] Đọc danh mục qua `backend/src/main/java/vn/football/catalog/Competition.java` và `backend/src/main/java/vn/football/catalog/CatalogImporter.java`. Xác minh quốc gia, mùa, giai đoạn, đội và phạm vi thành viên theo [data-model.md](data-model.md) `league.id`, `league.provider`, `league.external_id`, `league.name`, `league.country`, `season.id`, `season.league_id`, `season.start_year`, `season.starts_on`, `season.ends_on`, `season.label`, `season.is_current`, `season.coverage`, `stage.id`, `stage.season_id`, `stage.name`, `stage.group_code`, `stage.has_table`, `team.id`, `team.provider`, `team.external_id`, `team.name`, `participation.season_id`, `participation.team_id`, `participation.active`. Giữ đội play-off ngoài bảng chính. Lưu biên và khoảng đã xác nhận. Theo [data-model.md](data-model.md#chuyển-định-danh-real-sang-highlightly) `season_evidence.league_id`, `season_evidence.start_year`, `season_evidence.starts_on`, `season_evidence.ends_on`, `season_evidence.zone`, `season_evidence.source_url`, `season_evidence.verified_at`, `season_evidence.confirmed_ranges`.
- [X] T148 [US1] Chuẩn hóa /matches trong `backend/src/main/java/vn/football/matches/FixtureImporter.java` theo [data-model.md](data-model.md) `fixture.id`, `fixture.provider`, `fixture.external_id`, `fixture.season_id`, `fixture.stage_id`, `fixture.round`, `fixture.home_id`, `fixture.away_id`, `fixture.kickoff_at`, `fixture.scheduled_date`, `fixture.schedule_zone`, `fixture.status`, `fixture.home_goals`, `fixture.away_goals`, `fixture.home_pen`, `fixture.away_pen`, `fixture.finished_at`, `fixture.detail_revision`. Cách ly trạng thái lạ, tách luân lưu, kiểm tra đủ trang, vô hiệu chi tiết khi ngữ cảnh thay đổi và giữ bản cũ nếu lỗi.
- [X] T149 [US1] Thay nguồn cố định trong `backend/src/main/java/vn/football/matches/ScheduleRepository.java` bằng đợt hoạt động. Giữ múi giờ, bộ lọc, phân biệt thiếu dữ liệu với ngày trống và ẩn phút hiện tại ở Real. Chạy T145–T146 trên bản thử độc lập. Trả meta.unconfirmedLeagueIds theo [API](contracts/api.md) và hiển thị cảnh báo trong `frontend/components/Schedule.jsx` theo [UI](contracts/ui.md).

## Phase 20: US2 — Diễn biến và thống kê (P2)

**Mục tiêu và kiểm tra độc lập** · FR-005–007, SC-004. Mở trực tiếp trận 1325438390 và mẫu 1319237153. Kiểm tra hai cột đúng đội, thiếu khác 0, quay lại lịch giữ bộ lọc và vị trí.

- [X] T150 [P] [US2] Tạo `backend/src/test/java/vn/football/matches/HighlightlyDetailIT.java` với đội đảo thứ tự, sự kiện 45+2, bàn hủy, hai tổng 27 và 28, tỷ số thay đổi khi đang tải và phản hồi sai ID.
- [X] T151 [P] [US2] Bổ sung `frontend/tests/e2e/match-detail.spec.js` kiểm tra sự kiện cùng phút, nhãn hủy bàn, thay người, thẻ, luân lưu, chỉ số thiếu và quay lại lịch theo [UI](contracts/ui.md).
- [X] T152 [US2] Ánh xạ /matches/{id} trong `backend/src/main/java/vn/football/matches/MatchDetailImporter.java` theo [data-model.md](data-model.md) `match_event.fixture_id`, `match_event.event_key`, `match_event.period`, `match_event.minute`, `match_event.added_minute`, `match_event.ordinal`, `match_event.kind`, `match_event.team_id`, `match_event.player_id`, `match_event.related_player_id`, `match_event.revoked`. Xác minh đội, mùa và phiên bản, thay toàn bộ sự kiện khi thiếu khóa, bỏ qua dự đoán.
- [X] T153 [US2] Chuẩn hóa thống kê theo ID đội trong `backend/src/main/java/vn/football/matches/MatchDetailImporter.java` và đọc theo đợt ở `backend/src/main/java/vn/football/matches/MatchDetailRepository.java` theo [data-model.md](data-model.md) `match_stats.fixture_id`, `match_stats.team_id`, `match_stats.possession_pct`, `match_stats.shots`, `match_stats.shots_on_target`, `match_stats.corners`, `match_stats.yellow_cards`, `match_stats.red_cards`. Chỉ gọi /statistics/{matchId} khi cần và đủ lượt. Để null khi tổng chưa xác nhận, loại trận khỏi bằng chứng SC-004 và chạy T150–T151.

## Phase 21: US3 — Bảng xếp hạng (P2)

**Mục tiêu và kiểm tra độc lập** · FR-008, SC-005. Dùng bảng 18 và 20 đội cùng mẫu hai bảng. Chuyển mùa và bảng phải đổi đúng thứ tự, điểm và mốc xác nhận, kể cả khi bằng điểm hoặc bị trừ điểm.

- [X] T154 [P] [US3] Viết `backend/src/test/java/vn/football/standings/HighlightlyStandingsIT.java` cho bảng thiếu đội, đội trùng, đội chỉ đá play-off, trừ điểm, mốc cũ và lỗi giữa các nhóm. Đối chiếu hiệu số +30, −30 và bảng thiếu số bàn theo FR-008.
- [X] T155 [P] [US3] Mở rộng `frontend/tests/e2e/standings.spec.js` cho đổi mùa và bảng liên tiếp, bảng cập nhật chậm, đội đã rời mùa và giai đoạn không xếp hạng.
- [X] T156 [US3] Nhập groups[].standings và total trong `backend/src/main/java/vn/football/standings/StandingsImporter.java` theo [data-model.md](data-model.md) `table_snapshot.id`, `table_snapshot.stage_id`, `table_snapshot.published_at`, `table_snapshot.confirmed_at`, `table_snapshot.import_id`, `table_row.snapshot_id`, `table_row.team_id`, `table_row.rank`, `table_row.played`, `table_row.won`, `table_row.drawn`, `table_row.lost`, `table_row.goals_for`, `table_row.goals_against`, `table_row.goal_difference`, `table_row.points`. Chỉ đọc bản đầy đủ mới nhất của đúng đợt trong `backend/src/main/java/vn/football/standings/StandingsRepository.java`, đối chiếu T154–T155.

## Phase 22: US4 — Tìm kiếm, đội hình, cầu thủ và phong độ (P2)

**Mục tiêu và kiểm tra độc lập** · FR-009–012, SC-006. Tìm hai cầu thủ trùng tên, mở đúng đội và mùa, đổi CLB, kiểm tra 177254 với 35 trận/27 bàn và 16 trận/15 bàn. Kiểm tra phong độ khi có 0, 3 và 6 trận.

- [X] T157 [P] [US4] Tạo `backend/src/test/java/vn/football/catalog/HighlightlyPlayerIT.java` cho ID thiếu, bí danh mơ hồ, chuyển đội, trùng dòng perCompetition, hết lượt giữa đội hình và khôi phục lần nhập.
- [X] T158 [P] [US4] Bổ sung `frontend/tests/e2e/profiles.spec.js` cho tìm một phần tên, hồ sơ theo đội, bàn thắng 0, thiếu kiến tạo, đội hình chưa có, đổi mùa và phong độ kể cả thắng luân lưu.
- [X] T159 [US4] Tạo `backend/src/main/java/vn/football/catalog/HighlightlyRoster.java` để tìm ứng viên từ lineups và players, xác minh ID và vị trí qua hồ sơ, đối chiếu danh sách đăng ký từng đội theo mùa. Lưu bằng chứng và chặn công bố đội hình dở dang theo [data-model.md](data-model.md) `player.id`, `player.provider`, `player.external_id`, `player.name`. Đối chiếu ID đăng ký đầu mùa và mọi bổ sung theo [hợp đồng](contracts/highlightly.md), gồm người chưa ra sân và đã chuyển đi.
- [X] T160 [US4] Chuyển `backend/src/main/java/vn/football/catalog/PlayerImporter.java` sang perCompetition của giải quốc nội qua bí danh đã xác minh theo [data-model.md](data-model.md) `player_season_team.player_id`, `player_season_team.season_id`, `player_season_team.team_id`, `player_season_team.position`, `player_season_team.appearances`, `player_season_team.goals`, `player_season_team.assists`. Lưu lại tiến độ từng ID, không cộng các CLB và không dùng đội hiện tại để suy ngược. Theo [data-model.md](data-model.md#chuyển-định-danh-real-sang-highlightly) `club_alias.provider`, `club_alias.season_id`, `club_alias.league_label`, `club_alias.club_label`, `club_alias.team_id`, `club_alias.evidence`.
- [X] T161 [US4] Lọc theo đợt đang hoạt động trong `backend/src/main/java/vn/football/catalog/SearchRepository.java` và `backend/src/main/java/vn/football/catalog/ProfileRepository.java`. Giữ lịch, kết quả và tối đa năm trận hoàn tất khi thiếu đội hình. Đối chiếu T157–T158.

## Phase 23: Polish & Cross-Cutting Concerns — Chuyển nguồn và nghiệm thu

- [X] T162 [P] Tạo `backend/src/test/java/vn/football/ingestion/ProviderSwitchIT.java` và mở rộng `frontend/tests/e2e/favorites.spec.js` cho tài khoản tách biệt, trận lưu trùng qua đội, mục ngoài phạm vi, lỗi giữa giao dịch và mục mới lưu sau chuyển. Đối chiếu [hợp đồng 002](../002-restrict-favorites/contracts/api.md).
- [X] T163 [P] Điều chỉnh `backend/src/main/java/vn/football/ingestion/SyncScheduler.java` và `backend/src/test/java/vn/football/ingestion/HighlightlySchedulerTest.java` theo [ngân sách](research.md#lịch-hạn-mức-và-độ-tin-cậy). Dùng đồng hồ giả kiểm tra lịch ngày/tuần, thử lại sau 6 giờ, luân phiên hồ sơ, chi tiết một lượt, khởi động lại và không gọi nguồn khi người dùng đọc. Theo [data-model.md](data-model.md#chuyển-định-danh-real-sang-highlightly) `sync_cursor.provider`, `sync_cursor.next_scope`, `sync_cursor.work_id`, `sync_cursor.data_at`, `sync_cursor.error_code`.
- [X] T164 Sau T162, tạo `backend/src/main/java/vn/football/ingestion/ProviderSwitch.java` theo [data-model.md](data-model.md#chuyển-định-danh-real-sang-highlightly) cho đợt chuyển nguồn. Kiểm tra báo cáo đúng thế hệ, trạng thái, tập ID và FK. Khóa ghi bóng đá, lưu ảnh trước chuyển, kích hoạt nguyên tử hoặc hoàn tác cả publication, giữ tài khoản và ID được tham chiếu. Thử báo cáo sai runId, cũ hơn ngưỡng, trùng cặp hoặc hết hạn khi kích hoạt theo [hợp đồng](contracts/highlightly.md). Theo [data-model.md](data-model.md#chuyển-định-danh-real-sang-highlightly) `provider_batch.batch_id`, `provider_batch.provider`, `provider_batch.previous_batch_id`, `provider_batch.status`, `provider_batch.coverage_run_id`, `provider_batch.activated_at`.
- [X] T165 Thay lọc nguồn cứng trong `backend/src/main/java/vn/football/favorites/SelectionRepository.java` và kiểm tra `backend/src/main/java/vn/football/favorites/FavoriteScheduleRepository.java` theo đợt hoạt động. Giữ quyền của 002, mục ngoài phạm vi có available=false và bỏ lưu được. Chạy T162 và diễn tập hoàn tác trên bản sao DB trước khi dùng dữ liệu thật.
- [ ] T166 Sau T144 và US1–4, bổ sung `backend/src/test/java/vn/football/ingestion/CoverageTest.java` rồi dùng chung bộ chuẩn hóa và xác thực của các bộ nhập trong `backend/src/main/java/vn/football/ingestion/CoverageRunner.java` ở chế độ không công bố. Kiểm tra đủ trang lịch, năm mục từng cặp, phiên bản, hạn từng bằng chứng, lưu tiến độ và báo cáo nguyên tử theo [hợp đồng](contracts/highlightly.md). Tiếp tục T062 và phần coverage của T120 theo `specs/001-track-football/quickstart.md`. Chỉ đánh dấu khi đúng runId, đúng 10 cặp, mọi mục PASS và mã thoát 0. Nếu thiếu, ghi lý do vào `specs/001-track-football/acceptance.md`.
- [X] T167 [P] Kiểm tra không lộ khóa qua `scripts/test-compose-auth.ps1`, chạy Maven verify, Vitest, build, Playwright theo `specs/001-track-football/quickstart.md` và `frontend/tests/modes-smoke.mjs` với nguồn cố định. Kiểm tra khởi động Demo, Free, Real và chuyển lại không mất volume. Lưu kết quả ở `specs/001-track-football/highlightly-regression.md`.
- [X] T168 [P] Cập nhật `README.md` và `specs/001-track-football/quickstart.md` theo lệnh thực tế để cấu hình khóa, chạy coverage, đọc giới hạn, tiếp tục đợt, chuyển nguồn và hoàn tác. Nêu rõ Free còn dùng kho API-Football. Thử khối PowerShell với báo cáo hợp lệ và các ca từ chối trước khi bật đồng bộ.
- [ ] T169 Sau T165–T168, nhập vùng tạm trên bản sao Real, kiểm tra lại dữ liệu trước kích hoạt và thực hiện T066 cùng phần còn lại T120. Ghi vào `specs/001-track-football/acceptance.md` từng cặp, mốc nguồn, ID, hai số sút trúng đích và tổng sút nếu có, bảng, hồ sơ và lịch trước/sau mô phỏng. Hoàn tác nếu sai. Tách bằng chứng này khỏi T067/T121 và chỉ kết luận SC-001–006 khi đủ cả hai.

## Dependencies & Execution Order — Highlightly

- T133–T135 → T136–T144 → US1 → (US2, US3, US4) → T162–T165 → T169.
- T136–T138 có thể chạy cùng nhau. Sau T139, chạy T140 cùng T141. T143 cần T141–T142. T144 kiểm tra khả năng nguồn trước khi nhập hàng loạt.
- T166 cần T144 và các bộ nhập US1–4. T164 kiểm thử bằng báo cáo cố định trước khi chạy T166 thật. T167–T168 chạy song song sau T165 kể cả khi T166 chờ lượt. T169 cần cả T166. T121 có thể đo độc lập.
- US5 thuộc 002. T162 và T165 chỉ kiểm tra tương thích khi chuyển nguồn. Giữ các nhiệm vụ nghiệm thu trước đây đang mở đến khi đối chiếu đủ bằng chứng.

## Parallel Examples — Highlightly

| Luồng | Cặp việc độc lập | Điểm kiểm tra |
|---|---|---|
| US1 | T145 và T146 | T149 |
| US2 | T150 và T151 | T153 |
| US3 | T154 và T155 | T156 |
| US4 | T157 và T158 | T161 |

## Implementation Strategy — Highlightly

Dừng ở T149 để trình diễn MVP bằng mẫu cố định trong DB cách ly. Sau đó
tích hợp từng luồng P2, chạy lại kiểm thử liên quan trước khi ghép. Khi
nguồn thật chưa đủ bằng chứng, tiếp tục kiểm thử ngoại tuyến và giữ bản
đang phục vụ. T169 là nghiệm thu trên bản sao, không tự chuyển production.

## Phase 24: Convergence

Phạm vi T133–T169. Dùng nguồn cố định và DB cách ly cho các sửa đổi dưới đây. Giữ T166 và T169 mở cho đến khi đạt riêng các điều kiện đã ghi ở Phase 23. Các đường dẫn Java tương đối tính từ `backend/src/main/java/vn/football/`, kiểm thử tương ứng trong `backend/src/test/java/vn/football/`.

- [X] T170 CRITICAL F1 [US1] Kiểm tra lại ngữ cảnh ID đã liên kết trong `ingestion/ProviderIdentity.bindExistingFixture` và `matches/FixtureImporter.saveHighlightly` trước UPDATE, kể cả đường `HighlightlySchedule.refreshSeason`. Cách ly ID trùng giữa hai giải hoặc mùa và thay đổi đội, vòng, giai đoạn chưa có bằng chứng đính chính. Thử đồng bộ riêng từng mùa, giữ nguyên trận đã lưu khi xung đột và giữ ID khi đổi ngày hợp lệ theo Constitution I, FR-001, T141, T148 (contradicts)
- [X] T171 CRITICAL F2 Đối chiếu từng bằng chứng với dữ liệu cùng batch và publication trong `ingestion/ProviderSwitch.checkIds` trước và sau install. Xác minh trận, hai đội, giờ và tỷ số, bảng đúng giai đoạn, diễn biến cùng hai số sút trúng đích và tổng sút nếu có trên trận mẫu chi tiết, hồ sơ đúng đội và tập đăng ký từng đội. Sửa `ProviderSwitchIT` đang kích hoạt được với publication rỗng và bằng chứng dựng rời. Thử sai ID, thiếu dữ liệu và sai đợt, giữ nguyên bản đang phục vụ theo Constitution I, III, T164, T166 (partial)
- [X] T172 CRITICAL F3 Kiểm tra riêng từng mốc verifiedAt, through, fetchedAt và hạn của từng nguồn trước khi gộp trong `catalog/Competition`, `catalog/HighlightlyRoster`, `catalog/PlayerImporter` và `ingestion/CoverageRunner`. Giữ mốc lấy gốc khi dùng lại cache hoặc roster_checkpoint, kể cả khi không gọi mạng. Thử một thông báo tương lai giữa các mốc hợp lệ, bằng chứng hết hạn khi tiếp tục và khi kích hoạt. Không cấp PASS hay công bố hồ sơ từ bằng chứng sai hạn theo Constitution I, III, FR-010, T159–T160, T166 (partial)
- [X] T173 CRITICAL F4 Bổ sung kiểm thử tích hợp PostgreSQL 19 cho `SyncScheduler.Real.run` với đồng hồ giả và `CoverageRunner.Highlightly.run` với phản hồi cố định. Kết nối bộ đếm vào client thực sự được sử dụng thay cho mock rời trong `HighlightlySchedulerTest`. Kiểm tra đọc API không tốn lượt, ngắt giữa trang, khởi động lại, 6 giờ, ngày, tuần, chi tiết một lượt, báo cáo 10 cặp × 5 mục và không đổi publication công khai. Thử cả thành công và thất bại, không tính mẫu là nghiệm thu thật theo Constitution V, T163, T166 (missing)
- [X] T174 HIGH F5 Làm cho chu trình kích hoạt → lưu đội và trận mới → hoàn tác → chuẩn bị và kích hoạt lại an toàn trong `ingestion/ProviderSwitch.install`, `catalog/CatalogImporter` và `matches/FixtureImporter`. RETAIN giữ thực thể nhưng việc khôi phục bảng *_source làm mất liên kết mới, lần INSERT lại có thể trùng UNIQUE(provider,external_id). Thử hai chủ tài khoản, phục hồi đúng ID, không nhân bản và mục ngoài phạm vi vẫn bỏ lưu được theo FR-013, T162, T164–T165 (partial)
- [X] T175 HIGH F6 Tách tập đội có đăng ký theo mùa khỏi số đội của bảng chính trong `catalog/HighlightlyRoster.verify`, `ingestion/CoverageRunner.checkPlayers`, `ingestion/CoverageGate` và `scripts/assert-highlightly-coverage.ps1`. Đối chiếu ID theo đúng phạm vi thay cho ép roster bằng 18 hoặc 20. Thử mùa đủ 18 đội bảng chính và thêm đội chỉ đá play-off, thiếu đăng ký một đội bắt buộc vẫn phải bị từ chối ở cả Java và PowerShell theo FR-008, FR-010, T147, T159, T166 (contradicts)
- [X] T176 HIGH F7 Đối chiếu base_version với DB gốc và cấu hình ngay khi mở lại đợt OPEN trong `ingestion/ProviderSwitch.open`, trước khi `CoverageRunner` dùng cache hoặc tiêu lượt. Giữ kiểm tra dưới khóa lúc kích hoạt. Thử cùng batch với UUID mới, thay danh mục hoặc bản gốc phải dừng với lý do rõ và không trả PASS cho đợt không thể kích hoạt. Cập nhật `specs/001-track-football/quickstart.md` theo T164, T166, T168 (partial)
- [X] T177 HIGH F8 Phân biệt thiếu ngân sách trước yêu cầu tùy chọn với HTTP 429 trong `ingestion/HighlightlyClient`, `matches/MatchDetailImporter` và `ingestion/SyncScheduler`. Khi /statistics trả 429, dừng đợt, lưu tiến độ và thời gian chờ, giữ bản đầy đủ cũ thay vì nuốt QUOTA rồi xóa và ghi lại thống kê. Thử cả trường hợp /matches đã đủ chỉ tốn một lượt và trường hợp chỉ có số trúng đích theo FR-007, plan bước 3, T140, T153, T163 (contradicts)
- [X] T178 HIGH F9 Bảo đảm luân phiên hồ sơ qua các ngày trong `ingestion/SyncScheduler.Real` khi hàng đợi detail và missing liên tục vượt ngân sách. Lưu vị trí tiếp tục cả khi dừng ở kiểm tra remaining trước yêu cầu, ưu tiên việc dở dang và giữ 5 lượt dự phòng. Thử nhiều ngày với hàng trăm trận thiếu dữ liệu, kiểm tra lịch ngày, tuần, giới hạn thử lại và tiến độ hồ sơ qua khởi động lại theo plan luồng 2, T160, T163 (partial)
- [X] T179 HIGH F10 Đồng bộ chính sách chạy Real giữa `compose.production.yaml`, `ingestion/RealSyncGuard`, `backend/src/main/resources/db/production/afterMigrate.sql` và `scripts/test-compose-auth.ps1`. Vai trò web hiện không đọc được sync_due và không được ghi import_run. Tách quyền tác vụ khỏi web hoặc chặn cấu hình bật đồng bộ trong tiến trình chỉ đọc và tài liệu hóa cách chạy được hỗ trợ. Thử với đúng vai trò PostgreSQL, giữ quyền tối thiểu, mặc định tắt và khóa chỉ ở backend theo plan bước 4, T134, T139, T167–T168 (partial)
- [X] T180 MEDIUM F11 Ghi rõ cặp, mục, ID mẫu và các trường thiếu đã kiểm tra trong `ingestion/CoverageRunner` và `ingestion/CoverageGate`. Phân biệt thiếu sự kiện, thiếu từng số sút, sai bằng chứng và hết hạn thay cho DIRECT_TOTALS_OR_EVENTS_MISSING hoặc quy mọi lỗi xác thực thành EXPIRED_EVIDENCE. Kiểm thử báo cáo bị ngắt vẫn đủ 10 dòng, các mục chưa chạy là NOT_CHECKED và không chứa bí mật theo plan luồng 3, SC-004, T166 (partial)
- [X] T181 MEDIUM F12 Kết nối hợp đồng `ingestion/FootballSource.java` với đường nhập Highlightly thực tế cho lịch, bảng, chi tiết và hồ sơ. Dùng chung dữ liệu chuẩn hóa giữa coverage và đồng bộ, tránh để interface cùng các kiểu Detail, Table, Player không có triển khai. Thử hợp đồng với mẫu cố định và kiểm tra cô lập Demo, Free theo plan bước 1, T138, T142 (partial)

## Phase 25: Convergence

- ~~T182~~ Được thay thế bởi T185 cho trường hợp thiếu tệp. Chỉ áp dụng tùy chọn khi nhập đăng ký đầy đủ. HIGH F13 Chuẩn bị và đối chiếu 10 tệp cục bộ `backend/target/reports/registrations/<leagueId>-<season>.json` theo [hợp đồng](contracts/highlightly.md) trước khi chạy lại T166. Xác minh đăng ký đầu mùa, các bổ sung, URL, thời điểm và liên kết ID Highlightly theo đội, kể cả đội chỉ đá play-off. Kiểm tra đầu vào ngoại tuyến trước khi tiêu lượt. Ghi phạm vi còn thiếu vào [acceptance.md](acceptance.md), không dùng suy đoán theo tên hoặc mẫu thử để cấp PASS theo FR-010, T159, T166 (missing)
- [X] T183 HIGH F14 Chuẩn bị bản sao Real được phép kiểm thử trên volume ngoài `hly001rehearsal_pg19` theo [quickstart](quickstart.md#chế-độ-real-trên-docker) và `compose.rehearsal.yaml`. Đối chiếu trạng thái nguồn, ID cũ, quyền sở hữu mục lưu, bằng chứng ánh xạ và ngân sách dùng chung trước khi chạy T166 trên chính bản sao. Không dùng báo cáo từ DB thăm dò để kích hoạt. Giữ T169 chờ T166 đạt 10/10 và mã thoát 0 theo plan bước 5, T164–T169 (partial)

## Phase 26 · Điều chỉnh FR-007 và FR-010

Các tiêu chí dưới đây thay yêu cầu cũ về bốn số sút và chứng từ bắt buộc trong T066 và T144–T182. Giữ T166 và T169 mở cho nghiệm thu thật.

- [X] T184 [US2] Đồng bộ hợp đồng, nhập và kiểm tra tổng sút nullable. Vẫn yêu cầu diễn biến và hai số trúng đích.
- [X] T185 [US4] Xác minh đội hình theo trận khi thiếu tệp, giữ quy trình đăng ký đầy đủ, hiển thị squadPartial và nhãn tiếng Việt.
- [X] T186 Kiểm thử coverage, đối chiếu trước kích hoạt, API và giao diện cho cả hai chế độ.

## Phase 27: Convergence

- [ ] T187 HIGH F15 Sau khi có lượt khả dụng, tiếp tục batch OPEN V24 từ [lần kiểm tra ngày 02/01](acceptance.md#kiểm-tra-lại-t166-ngày-02012027) theo [quickstart](quickstart.md). Dùng runId mới, kiểm tra lại thời hạn lịch và bảng mùa hiện tại, đối chiếu lại hai mùa Premier League, lấy hồ sơ và đội hình La Liga 2026/27 và kiểm tra đủ bảy cặp còn lại. Ghi kết quả từng mục, ngân sách và mã thoát. Chỉ đóng T166 khi đủ 50/50 mục hợp lệ và mã thoát 0 theo FR-001, FR-007, FR-010, FR-012 và T166 (partial)
- [ ] T188 HIGH F16 Sau khi T166 đạt, diễn tập chuyển và hoàn tác trên bản sao được phép kiểm thử theo [quickstart](quickstart.md). Bản sao hiện tại không có mục lưu cũ. Kiểm tra bằng hai tài khoản thử tách biệt có mục lưu trước và sau chuyển, đối chiếu ID, quyền sở hữu, bỏ lưu mục ngoài phạm vi và lưu bằng chứng trong [acceptance.md](acceptance.md). Nếu đổi DB hoặc thay dữ liệu nền, kiểm tra lại coverage trên đúng bản sao trước khi kích hoạt theo FR-013, bước 5 của plan, T165 và T169 (partial)
