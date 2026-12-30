# Tasks: Tài khoản và danh sách yêu thích

[Đặc tả 002](spec.md) · [Kế hoạch](plan.md) · [Nghiên cứu](research.md) · [Mô hình](data-model.md) · [Hợp đồng](contracts/api.md) · [Kiểm chứng](quickstart.md) · [Đặc tả 001](../001-track-football/spec.md)

## Format và Path Conventions

Mã T thuộc riêng 002. Mọi đường dẫn tính từ gốc repo. [P] cho phép chạy song song trong cùng nhóm khi đã đủ điều kiện. US1–US3 đều P1 trong 002, thuộc P3 của 001. Các tuyến dưới đây có tiền tố /api/v1.

Mỗi thay đổi hành vi đi qua kiểm thử đỏ đúng nguyên nhân, triển khai tối thiểu, chạy xanh rồi tái cấu trúc. Ghi lệnh, kết quả trước và sau, lỗi còn lại và bằng chứng đã che bí mật vào specs/002-restrict-favorites/acceptance.md. Không đánh dấu đạt nếu ca bị bỏ qua hoặc thiếu môi trường.

## Phase 1: Setup — Đường cơ sở và môi trường

- [X] T001 Viết kiểm thử cô lập đỏ trong scripts/test-compose-auth.ps1 (-Mode demo|free|real, -IsolationOnly, dừng khi sai), tạo compose.test.yaml ghi đè tên volume, thư mục báo cáo và kho Free theo quickstart.md. Chạy bộ 001 trên Demo theo specs/002-restrict-favorites/quickstart.md, ghi riêng 52 unit, 10 tích hợp, 11 Vitest, 32 Playwright và 2 Node dự kiến cùng sai lệch thực tế vào specs/002-restrict-favorites/acceptance.md. Dùng volume thử độc lập.
- [X] T002 Trước khi thêm dependency, viết và chạy kiểm thử GET 001 qua HTTP trong scripts/test-public-routes.ps1, gồm health, lịch, tra cứu và mô phỏng. Thêm Spring Security, Resource Server, JOSE, Spring Mail, Bouncy Castle và Security Test theo BOM phù hợp trong backend/pom.xml. Trong cùng thay đổi thêm backend/src/main/java/vn/football/security/SecurityConfig.java chỉ mở đúng GET công khai 001, mặc định từ chối phần còn lại, không kích hoạt cho coverage không web. Kiểm tra chặn tuyến ngoài danh sách và chạy lại GET ngay.
- [X] T003 Tạo kiểm tra cấu hình đỏ cho Mailpit, cổng loopback, khóa thử theo mode và quyền đọc UID 10001 trong scripts/test-compose-auth.ps1. Kiểm tra không đưa bí mật vào image hoặc log.
- [X] T004 Khai báo biến mẫu không chứa giá trị thật trong .env.example, thêm quy tắc vào .gitignore và .dockerignore để loại khóa, thư, trace và tệp secrets khỏi Git và build context.
- [X] T005 Cấu hình Mailpit nội bộ 1025, giao diện 127.0.0.1:8025, bộ sinh khóa thử một lần và volume khóa chỉ đọc cho backend trong compose.yaml, compose.free.yaml và compose.real.yaml. Giữ configtree Real và quyền API_FOOTBALL_KEY hiện có.
- [X] T006 Chạy scripts/test-compose-auth.ps1 cho cả ba lớp cấu hình, kiểm tra khóa tồn tại qua restart, không dùng chung giữa mode và không chạm volume người dùng. Chạy scripts/test-public-routes.ps1 qua Next. Chặn Phase 2 nếu db, backend hoặc frontend Demo không Healthy.

**Quy tắc H5–H6 cho mọi phase** — Luôn ghép compose.test.yaml cuối cùng và chạy kiểm tra cô lập trước khi khởi động Compose thử nội bộ. Với T008–T010, T019–T021, T037–T038, T051–T052 và mọi IT kiểm tra quyền, dùng web context với springSecurity() hoặc HTTP qua cổng thực. Đối chiếu ca cho phép và từ chối với SecurityFilterChain thật, không dùng standaloneSetup làm bằng chứng phân quyền. T025, T042 và T054 kiểm tra thêm qua Next.js.

## Phase 2: Foundational — Điều kiện bắt buộc

### Tests

- [X] T007 [P] Viết backend/src/test/java/vn/football/security/SchemaIT.java với Testcontainers PostgreSQL 19 kiểm tra DB mới, nâng V9, ID cũ, khóa ngoại, duy nhất, chỉ mục và cô lập football_demo.public, football.free_archive, football.public.
- [X] T008 [P] Viết backend/src/test/java/vn/football/security/PublicRoutesIT.java kiểm tra mọi GET công khai 001 khi thiếu hoặc sai cookie, health khi chưa công bố, 503 nghiệp vụ, mặc định từ chối và coverage không có web.
- [X] T009 [P] Viết backend/src/test/java/vn/football/security/RequestPolicyIT.java kiểm tra GET /auth/csrf, CSRF và Origin cho POST, PUT, DELETE, lỗi JSON tiếng Việt, không cache và không chuyển hướng đăng nhập.
- [X] T010 [P] Viết backend/src/test/java/vn/football/security/JwtSessionIT.java với đồng hồ cố định kiểm tra chữ ký, thuật toán, kid, issuer, audience, mốc thời gian, sai chủ, phiên hết hạn hoặc thu hồi và JWT khác mode.
- [X] T011 [P] Viết frontend/tests/unit/private-api.test.js cho 204, 401, 403, 409, 429, 503, lỗi mạng, token CSRF mới, hủy yêu cầu và bỏ phản hồi sai phiên.

### Implementation

- [X] T012 Tạo migration cộng thêm backend/src/main/resources/db/migration/V10__accounts_and_favorites.sql cho 7 bảng, ràng buộc và chỉ mục theo data-model.md `user_account.id`, `user_account.email_key`, `user_account.password_hash`, `user_account.verified_at`, `user_account.created_at` · data-model.md `login_session.sid`, `login_session.account_id`, `login_session.view_id`, `login_session.issued_at`, `login_session.expires_at`, `login_session.revoked_at` · data-model.md `mail_challenge.id`, `mail_challenge.account_id`, `mail_challenge.purpose`, `mail_challenge.job_id`, `mail_challenge.attempt_no`, `mail_challenge.token_hash`, `mail_challenge.expires_at`, `mail_challenge.consumed_at`, `mail_challenge.invalidated_at`, `mail_challenge.state` · data-model.md `mail_job.id`, `mail_job.account_id`, `mail_job.purpose`, `mail_job.state`, `mail_job.attempts`, `mail_job.next_try_at`, `mail_job.lease_until`, `mail_job.generation` · data-model.md `auth_limit.scope`, `auth_limit.key_hash`, `auth_limit.window_start`, `auth_limit.count` · data-model.md `favorite_team.account_id`, `favorite_team.team_id`, `favorite_team.created_at` · data-model.md `favorite_fixture.account_id`, `favorite_fixture.fixture_id`, `favorite_fixture.created_at`. Không sửa V1–V9.
- [X] T013 Khai báo PUBLIC_ORIGIN, mode, SMTP, khóa và đồng hồ trong backend/src/main/resources/application.yml và backend/src/main/java/vn/football/security/AuthProperties.java. Tách cấu hình web khỏi coverage, không dùng khóa thử khi thiếu khóa production.
- [X] T014 Tạo backend/src/main/java/vn/football/security/SessionRepository.java cấp, tra, khóa, thu hồi phiên theo tài khoản và kiểm tra viewId theo data-model.md login_session.view_id. Khóa tài khoản trước phiên khi ghi.
- [X] T015 Triển khai backend/src/main/java/vn/football/security/JwtService.java với Nimbus RS256, khóa tin cậy theo mode và kid, hạn 30 phút, đối chiếu sub và sid với phiên mỗi lần truy cập riêng theo research.md.
- [X] T016 Mở rộng cấu hình tối thiểu T002, tách chuỗi lọc trong backend/src/main/java/vn/football/security/SecurityConfig.java và backend/src/main/java/vn/football/security/CsrfController.java cho GET công khai, auth và favorites. Chỉ đọc JWT từ cookie, kiểm tra Origin, CSRF, no-store, lỗi hợp đồng, chống nhúng trang và mặc định từ chối.
- [X] T017 Thêm frontend/lib/privateApi.js qua rewrite cùng nguồn, quản lý CSRF, X-Session-View, lỗi và 204, hủy phản hồi cũ. Giữ frontend/lib/api.js cho GET công khai.
- [X] T018 Chạy lại T007–T011 và toàn bộ mốc T001 qua Docker Demo, ghi vào specs/002-restrict-favorites/acceptance.md. Chỉ mở US1 khi các ca nền xanh và lịch, mô phỏng, health hoạt động.

## Phase 3: User Story 1 — Khách và tài khoản (P1, MVP nội bộ)

Mục tiêu FR-001, FR-002, FR-003, FR-008, FR-009, FR-010. Thử độc lập từ lịch đã lọc với khách, Mailpit và một email mới. Hoàn thành đăng nhập không tự lưu. Đo SC-004 sau khi US2 có nút lưu thật.

### Tests for User Story 1

- [X] T019 [P] [US1] Viết backend/src/test/java/vn/football/account/RegistrationContractIT.java cho POST /auth/register, /auth/verification/resend, /auth/verify. Kiểm tra 202 chung, 204, email trùng, từ chối mật khẩu ở register, bỏ qua thư không kích hoạt, đặt mật khẩu ở verify trên thiết bị khác, đăng ký lại sau 48 giờ, mã sai mục đích, hết hạn, đã dùng và GET không tiêu thụ mã.
- [X] T020 [P] [US1] Viết backend/src/test/java/vn/football/account/LoginContractIT.java cho POST /auth/login, GET /auth/session, POST /auth/logout. Kiểm tra 401 chung kể cả chưa xác minh, cookie, viewId, CSRF và 204.
- [X] T021 [P] [US1] Viết backend/src/test/java/vn/football/account/RecoveryContractIT.java cho POST /auth/forgot-password và /auth/reset-password, kiểm tra phản hồi chung, liên kết sai, dùng lại và đặt lại thành công giữ nguyên chủ tài khoản.
- [X] T022 [P] [US1] Viết backend/src/test/java/vn/football/account/MailWorkerIT.java cho hai worker, lỗi SMTP, gửi lại thất bại giữ mã trước, lease hết hạn, callback muộn, dừng sau SMTP trước commit, thế hệ và lượt gửi cũ không thay mã mới, hai lần tiêu thụ đồng thời và việc thừa.
- [X] T023 [P] [US1] Viết backend/src/test/java/vn/football/account/CredentialPolicyTest.java và backend/src/test/java/vn/football/account/RateLimitIT.java kiểm tra chuẩn hóa email, biên mật khẩu, mã băm, cửa sổ giới hạn đồng thời, thông báo chung và Retry-After.
- [X] T024 [P] [US1] Viết frontend/tests/component/auth.test.jsx cho hủy, sai thông tin, gửi lại, quay lại đúng ngày, bộ lọc, vị trí và tiêu điểm. Kiểm tra không tự xác minh hoặc tự lưu.
- [X] T025 [P] [US1] Viết frontend/tests/e2e/account.spec.js dùng Mailpit và trình duyệt qua cổng 3000 qua Shell cho phần tài khoản của US1 (1–8, chuyển thao tác nút lưu và xác nhận lưu sang T042), cookie qua rewrite, đăng xuất và khôi phục. Dùng email riêng từng ca, không ghi thư vào trace.

### Implementation for User Story 1

- [X] T026 [US1] Tạo backend/src/main/java/vn/football/account/AccountRepository.java và backend/src/main/java/vn/football/account/CredentialPolicy.java theo data-model.md user_account.email_key và user_account.password_hash, áp dụng Argon2id và giới hạn mật khẩu theo research.md.
- [X] T027 [US1] Triển khai backend/src/main/java/vn/football/account/AuthLimiter.java với bộ đếm nguyên tử theo email và IP tin cậy, ngưỡng đăng nhập và gửi thư theo research.md, dọn cửa sổ cũ và trả lỗi theo hợp đồng.
- [X] T028 [US1] Tạo backend/src/main/java/vn/football/account/ChallengeService.java cho VERIFY và RESET, chỉ lưu hash mã, tách hạn, khóa tiêu thụ một lần và hủy mã cũ sau gửi lại thành công theo data-model.md mail_challenge.state.
- [X] T029 [US1] Triển khai backend/src/main/java/vn/football/account/MailWorker.java và backend/src/main/resources/mail/ cho hàng đợi PostgreSQL, lease, gộp việc, retry có giới hạn, timeout, liên kết fragment từ PUBLIC_ORIGIN và nội dung tiếng Việt, không log bí mật. Chỉ kích hoạt sau khi kiểm tra lại khóa ghép, lease và phiên bản theo data-model.md mail_challenge.job_id, mail_challenge.attempt_no và mail_job.generation.
- [X] T030 [US1] Tạo backend/src/main/java/vn/football/account/RegistrationService.java và backend/src/main/java/vn/football/account/RegistrationController.java cho đăng ký chỉ bằng email cùng giao dịch tạo việc, gửi lại, xử lý trùng và chờ quá hạn theo T019. Đặt hash lần đầu cùng giao dịch tiêu thụ mã và xác minh.
- [X] T031 [US1] Tạo backend/src/main/java/vn/football/account/LoginController.java và backend/src/main/java/vn/football/account/LoginService.java dùng AuthenticationManager, băm giả khi email vắng, kiểm tra lại hash trước cấp phiên, cookie HttpOnly theo mode, đổi CSRF, xem phiên và đăng xuất hiện tại.
- [X] T032 [US1] Tạo backend/src/main/java/vn/football/account/RecoveryService.java và backend/src/main/java/vn/football/account/RecoveryController.java cho quên và đặt lại, khóa tài khoản trước mã, đổi hash, hủy việc và mã cũ, thu hồi mọi phiên trong một giao dịch.
- [X] T033 [US1] Tích hợp frontend/components/AuthProvider.jsx vào frontend/app/layout.js và frontend/components/Shell.jsx để xác định phiên, hiển thị lời mời tại mục yêu thích, đăng nhập và đăng xuất, vẫn cho khách tra cứu.
- [X] T034 [US1] Xây dựng frontend/components/AuthDialog.jsx và frontend/lib/navigation.js cho đăng ký chỉ nhập email, gửi lại, đăng nhập, quên mật khẩu và trở về đúng ngữ cảnh nội bộ. Không chuyển tiếp URL bên ngoài.
- [X] T035 [US1] Tạo frontend/app/auth/verify/page.js và frontend/app/auth/reset/page.js đọc rồi xóa fragment, nhập mật khẩu lúc xác minh hoặc đặt lại, chờ xác nhận chủ động, xử lý mã lỗi và yêu cầu đăng nhập lại. Đặt no-referrer và giới hạn script trong frontend/next.config.js, giữ rewrite.
- [X] T036 [US1] Chạy T019–T025 và xác minh qua Mailpit theo specs/002-restrict-favorites/quickstart.md, ghi bằng chứng phần tài khoản SC-006 vào specs/002-restrict-favorites/acceptance.md. Không yêu cầu nút lưu hoặc kiểm thử nhiều phiên ở mốc này.

## Phase 4: User Story 2 — Quản lý và đồng bộ yêu thích (P1)

Mục tiêu FR-002, FR-004, FR-005, FR-007, FR-011. Dùng tài khoản A đã xác minh, đội X và trận M ngày D, hai thiết bị cùng mode. Đạt SC-001, SC-002 và SC-005 khi không lộ dữ liệu, không trùng trận và đồng bộ đúng hai chiều.

### Tests for User Story 2

- [X] T037 [P] [US2] Viết backend/src/test/java/vn/football/favorites/FavoritesContractIT.java cho GET /favorites, GET /favorites/matches với date và tz, danh sách rỗng, teams và matches ngoài ngày D, tên trùng, mục ngừng công bố còn bỏ được, viewId, savedDirectly, savedTeamIds, stale, 400 và 503.
- [X] T038 [P] [US2] Viết backend/src/test/java/vn/football/favorites/SelectionContractIT.java cho PUT và DELETE /favorites/teams/{teamId} và /favorites/matches/{matchId}. Thử 204 lặp, 404, khách, CSRF sai, accountId từ khách và bỏ mục đã khuất.
- [X] T039 [P] [US2] Viết backend/src/test/java/vn/football/favorites/FavoriteScheduleIT.java cho cả 4 kịch bản US2, hai đội cùng lưu, tên trùng, nhập lại, đổi ngày, thiếu giờ, ranh giới hai múi giờ và nguồn mô phỏng.
- [X] T040 [P] [US2] Viết backend/src/test/java/vn/football/favorites/ConcurrentSelectionIT.java với hai phiên thật, điều khiển thứ tự commit cùng mục, khác mục và xác nhận không ghi đè toàn bộ danh sách.
- [X] T041 [P] [US2] Viết frontend/tests/component/favorites.test.jsx kiểm tra nút bàn phím và nhãn chữ, trạng thái tải, rỗng, lỗi, khách, không tự gửi lại ngoại tuyến và không hiện dấu sai khi phản hồi đến muộn.
- [X] T042 [P] [US2] Viết frontend/tests/e2e/favorites.spec.js hoàn thành US1 kịch bản 2–5 với nút lưu thật, thử ngày trống và bỏ mục không còn khả dụng, kiểm tra 6 lần thử của khách, đăng nhập từ lịch, 8 thay đổi hai chiều, mất kết nối trước và trong khi ghi, quay lại từ chi tiết và ẩn nút mô phỏng.

### Implementation for User Story 2

- [X] T043 [US2] Tạo backend/src/main/java/vn/football/favorites/SelectionRepository.java ghi riêng từng mục theo data-model.md favorite_team.team_id và favorite_fixture.fixture_id, khóa theo chủ, kiểm tra lại phiên, quyền nguồn và trạng thái công bố trước khi thêm.
- [X] T044 [US2] Tái dùng backend/src/main/java/vn/football/matches/ScheduleRepository.java trong backend/src/main/java/vn/football/favorites/FavoriteScheduleRepository.java, lọc ngày theo tz và EXISTS cho đội nhà, đội khách hoặc trận. Giữ nguồn, mốc xác nhận và trạng thái thiếu dữ liệu.
- [X] T045 [US2] Tạo backend/src/main/java/vn/football/favorites/FavoritesController.java và backend/src/main/java/vn/football/favorites/FavoritesService.java cho các tuyến T037–T038, đọc tóm tắt teams và matches cùng ngữ cảnh từ DB theo lô, chỉ lấy chủ từ phiên, trả lỗi đúng hợp đồng và xác nhận sau commit. Không gọi nhà cung cấp.
- [X] T046 [US2] Tạo frontend/lib/favorites.js lấy dấu lưu từ id trong teams và matches, đọc lại khi đăng nhập, mở trang, tải lại hoặc ghi thành công. Tách theo viewId, bỏ phản hồi lỗi thời, báo chưa xác nhận khi mất mạng và yêu cầu đối chiếu trước khi thử lại.
- [X] T047 [US2] Tạo frontend/components/FavoriteButton.jsx tích hợp frontend/components/MatchCard.jsx, frontend/components/MatchDetail.jsx và frontend/app/teams/[teamId]/page.js. Đặt nút ngoài liên kết, có aria-pressed, mời khách đăng nhập, loại SIMULATION.
- [X] T048 [US2] Tạo frontend/app/favorites/page.js và cập nhật frontend/components/Shell.jsx cho danh sách theo ngày, bỏ từng đội hoặc trận kể cả khi không có trận hôm đó. Phân biệt dấu trực tiếp và trận đi theo đội, hiện nhãn mục không còn khả dụng và cho bỏ lưu.
- [X] T049 [US2] Bổ sung lối về yêu thích trong frontend/app/matches/[matchId]/page.js và frontend/lib/navigation.js, giới hạn đường dẫn nội bộ và giữ bộ lọc, ngày, vị trí, tiêu điểm. Nối tải lựa chọn vào frontend/components/Schedule.jsx.
- [X] T050 [US2] Chạy T037–T042 cùng hồi quy lịch và hồ sơ, ghi kết quả SC-001, SC-002, SC-005 và số lượt API-Football phát sinh bằng 0 vào specs/002-restrict-favorites/acceptance.md.

## Phase 5: User Story 3 — Riêng tư khi đổi người và thu hồi phiên (P1)

Mục tiêu FR-002, FR-006, FR-010. Dùng A có X và M, B trống, hai tab và hai trình duyệt. Đạt SC-003 và SC-006 khi không lộ dấu, không ghi nhầm và đặt lại mật khẩu giữ danh sách.

### Tests for User Story 3

- [X] T051 [P] [US3] Viết backend/src/test/java/vn/football/security/SessionIsolationIT.java cho 401 hết hạn, 409 X-Session-View cũ trên PUT, DELETE và logout, truy cập chéo chủ và giao dịch đang chờ sau thu hồi.
- [X] T052 [P] [US3] Viết backend/src/test/java/vn/football/account/ResetRaceIT.java cho đặt lại đồng thời với đăng nhập, ghi yêu thích và dùng mã lần hai. Đối chiếu hai phiên cũ bị chặn ngay, mật khẩu mới giữ nguyên X và M.
- [X] T053 [P] [US3] Viết frontend/tests/component/session-privacy.test.jsx với đồng hồ giả cho hết hạn, 401, đổi tab, pagehide, pageshow, phản hồi cũ hoặc treo quá hạn FR-006, ẩn dữ liệu trong lúc xác nhận lại và lỗi mạng.
- [X] T054 [P] [US3] Viết frontend/tests/e2e/privacy.spec.js cho 10 vòng A → khách → B → A, Back, mở thẳng, đổi người khi tab cũ còn mở, đăng xuất riêng, đặt lại mật khẩu trên hai thiết bị và lựa chọn vô chủ. Đo giới hạn 30 giây sau thu hồi trên lịch, hồ sơ đội, chi tiết và yêu thích, kể cả phản hồi treo.

### Implementation for User Story 3

- [X] T055 [US3] Tích hợp kiểm tra lại chủ và viewId trong backend/src/main/java/vn/football/security/SessionRepository.java, backend/src/main/java/vn/football/favorites/FavoritesService.java và backend/src/main/java/vn/football/account/LoginService.java cho ghi và logout. Bảo đảm thu hồi thắng thao tác còn chờ sau commit.
- [X] T056 [US3] Hoàn thiện thứ tự khóa và xử lý tranh chấp giữa cấp phiên, khôi phục và gửi thư trong backend/src/main/java/vn/football/account/RecoveryService.java và backend/src/main/java/vn/football/account/MailWorker.java theo T052, không cấp lại phiên từ mật khẩu cũ.
- [X] T057 [US3] Nối sự kiện đổi phiên giữa các tab, kiểm tra khi quay lại, hẹn giờ hết hạn và kiểm tra phiên mỗi 20 giây trên mọi trang có dữ liệu riêng, che khi lỗi mạng và áp hạn cứng 30 giây kể từ lúc bắt đầu lần xác nhận hợp lệ gần nhất trong frontend/components/AuthProvider.jsx. Không truyền token giữa tab hoặc tải danh sách nền.
- [X] T058 [US3] Xóa trạng thái riêng, hủy yêu cầu trước đổi người và che trang khi khôi phục lịch sử trong frontend/lib/privateApi.js, frontend/lib/favorites.js và frontend/app/favorites/page.js. Không nhận mục vô chủ, không gửi lại thao tác của A cho B.
- [X] T059 [US3] Viết kiểm thử với đồng hồ cố định trong backend/src/test/java/vn/football/security/RetentionIT.java rồi tạo backend/src/main/java/vn/football/security/RetentionJob.java dọn đăng ký chờ sau 48 giờ, phiên, mã và việc hết hiệu lực theo data-model.md, giữ lựa chọn qua đăng xuất và khôi phục.
- [X] T060 [US3] Chạy T051–T054, T059 và hồi quy US1–US2, đối chiếu SC-003 và SC-006 trong specs/002-restrict-favorites/acceptance.md. Ghi rõ độ trễ hiển thị thu hồi từ xa và việc backend từ chối ngay.

## Phase 6: Polish & Cross-Cutting Concerns — Docker, hồi quy và nghiệm thu

- [X] T061 [P] Mở rộng scripts/test-compose-auth.ps1 bằng ca đỏ cho production thiếu khóa, sai miền, thiếu SMTP, bật Mailpit, cổng thừa, cookie thiếu Secure, quyền DB và thay khóa ký.
- [X] T062 [P] Tạo scripts/test-favorites-load.js với dữ liệu thử độc lập theo specs/002-restrict-favorites/plan.md để đo p95 riêng cho đọc ngày và ghi từng mục. Kiểm tra dữ liệu sau tải và giới hạn băm đồng thời.
- [X] T063 [P] Thêm ca hồi quy frontend/tests/e2e/accessibility.spec.js cho điều hướng bàn phím, lỗi bằng chữ, tiêu điểm và vị trí cuộn sau đăng nhập. Kiểm tra lại trang công khai khi phiên lỗi.
- [X] T064 Tách tài khoản Flyway và quyền web tối thiểu theo schema trong db/init/ và backend/src/main/resources/application.yml, ghi hướng dẫn cấp quyền cho volume hiện hữu trong specs/002-restrict-favorites/quickstart.md. Kiểm tra trên bản sao V9.
- [X] T065 Tạo compose.production.yaml, vô hiệu Mailpit và khóa thử, gắn secrets chỉ cho backend, cấu hình SES SMTP STARTTLS bắt buộc và PUBLIC_ORIGIN HTTPS. Ghi bước xác minh miền, DKIM, SPF, DMARC, quyền gửi SES và quay lui trong specs/002-restrict-favorites/quickstart.md.
- [X] T066 Bổ sung kiểm thử và triển khai chỉ báo lỗi SMTP, tuổi hàng đợi, giới hạn đăng nhập và lọc thông tin nhạy cảm trong backend/src/test/java/vn/football/account/AuthLoggingTest.java và backend/src/main/java/vn/football/account/AuthTelemetry.java. Chạy T061, kiểm tra log, image và trace đã che bí mật.
- [X] T067 Build và chạy Docker Demo theo specs/002-restrict-favorites/quickstart.md. Chạy Maven verify, Node, Vitest, Next build và Playwright qua localhost:3000. Đối chiếu từng ca của 107 kiểm thử cũ và toàn bộ ca mới trong specs/002-restrict-favorites/acceptance.md.
- [X] T068 Đối chiếu riêng hồi quy 001 trong frontend/tests/e2e/simulation.spec.js và specs/002-restrict-favorites/acceptance.md với 20/20 thay đổi trong 30 giây, cảnh báo quá 120 giây, bản trùng, sai thứ tự, hủy bàn, mất mạng, thống kê thiếu và số 0. Bổ sung kiểm thử trước khi sửa sai lệch.
- [X] T069 Chạy lần lượt compose.real.yaml và compose.free.yaml cùng compose.yaml và lớp cuối compose.test.yaml, kiểm tra Real trống trả 503 có thử lại, coverage không cần web, Free 5 giải hai mùa bằng frontend/tests/free-smoke.mjs và yêu thích hai thiết bị. Xác nhận cách ly mode, restart và không tiêu hao quota do yêu thích.
- [X] T070 Chạy scripts/test-favorites-load.js và ghi máy đo, thời gian, p95 từng tuyến cùng kết quả so với mục tiêu dưới 500 ms vào specs/002-restrict-favorites/acceptance.md. Không dùng tài khoản thật.
- [ ] T071 Kiểm chứng staging có quyền gửi theo specs/002-restrict-favorites/quickstart.md bằng địa chỉ được phép, thử xác minh, đặt lại, đổi khóa và phục hồi bản sao. Ghi bằng chứng vào specs/002-restrict-favorites/acceptance.md, giữ mở nếu chưa có môi trường hoặc quyền gửi.
- [ ] T072 Đo SC-004 với 10 người thật dùng tài khoản đã xác minh, ghi ẩn danh từng thời gian và kết quả trong specs/002-restrict-favorites/acceptance.md. Cần ít nhất 9/10 lưu đúng mục trong 60 giây, không dùng thay T121 của 001.
- [X] T073 Cập nhật README.md và specs/002-restrict-favorites/quickstart.md, tổng hợp FR-001–FR-011, SC-001–SC-006 và năm nguyên tắc trong specs/002-restrict-favorites/acceptance.md. Chặn phát hành khi thiếu bằng chứng hoặc còn lỗi riêng tư, mất dữ liệu hay hồi quy. Giữ mở T120 và T121 trong specs/001-track-football/tasks.md.

## Dependencies & Execution Order

### Phase Dependencies

Phase 1 → Phase 2 → US1 (T036) → US2 (T050) → US3 (T060) → Phase 6 (T073).
Phase 2 là điều kiện bắt buộc. T001 cô lập môi trường rồi đo trước mọi thay đổi ứng dụng. T003 viết trước T005.
T061–T063 có thể chuẩn bị cùng lúc. T067–T069 dùng cùng cổng và volume thử nên chạy
tuần tự. T070–T072 có thể đo độc lập nếu dùng môi trường tách biệt.

### User Story Dependencies

US1 kiểm tra khách và tài khoản qua Mailpit, chưa cần lưu dữ liệu. Kiểm tra lời mời
từ mục yêu thích ở US1, còn nút lưu cụ thể ở T042. US2 dùng tài khoản thử đã xác minh
và kiểm tra danh sách từ đầu. US3 dùng dữ liệu A và B tạo sẵn, không phụ thuộc
vào thứ tự chạy các ca US1 và US2. Quyền truy cập và thu hồi phải có ngay từ
Phase 2 và US1. US3 kiểm chứng thêm cạnh tranh giữa các phiên và hoàn thiện giao diện.

### Within Each User Story

Chạy nhóm Tests trước Implementation. Chứng minh thất bại do thiếu hành vi,
không do lỗi biên dịch hay cấu hình. Hoàn thành mô hình, nghiệp vụ, API rồi tích hợp
giao diện. Chạy lại từng ca liên quan và các luồng công khai trước khi chuyển phase.

### Parallel Opportunities

| Ví dụ | Backend | Giao diện và E2E |
|---|---|---|
| US1 sau T018 | T019–T023 | T024–T025 |
| US2 sau T036 | T037–T040 | T041–T042 |
| US3 sau T050 | T051–T052 | T053–T054 |

Dùng dữ liệu và hộp thư riêng cho từng ca. Không chia sẻ khóa thử giữa mode.
Không chạy đồng thời hai tác vụ sửa cùng tệp.

## Implementation Strategy

**MVP nội bộ** hoàn thành Phase 1–3 để trình diễn tra cứu công khai, đăng ký,
xác minh, đăng nhập và khôi phục. Chưa phát hành quyền lưu yêu thích ở mốc này.

**Bàn giao tăng dần** thêm đồng bộ ở Phase 4, xác nhận quyền riêng tư và thu hồi
ở Phase 5. Chỉ đề nghị nghiệm thu 002 sau Phase 6. Theo dõi riêng T120 và T121
của [001](../001-track-football/tasks.md), không thay thế bằng dữ liệu Free hoặc đo SC-004 của 002.


## Phase 7: Convergence

- [X] T074 F1 · HIGH — Viết ca hồi quy trì hoãn CSRF và POST logout rồi ẩn và mở lại tab trong frontend/tests/component/session-privacy.test.jsx và frontend/tests/e2e/privacy.spec.js. Sửa frontend/lib/sessionGuard.js và frontend/lib/privateApi.js để việc ẩn tab không âm thầm hủy đăng xuất rồi hiện lại dữ liệu cũ. Khi chưa xác nhận, giữ che dữ liệu và cho thử lại đúng phiên, không đăng xuất nhầm tài khoản mới per FR-006, FR-008, T057, T058 (partial)
- [X] T075 F2 · HIGH — Thử hai thiết bị trong frontend/tests/e2e/favorites.spec.js khi một bên lưu hoặc bỏ lưu và bên kia đổi ngày trên trang yêu thích đang mở. Đồng bộ danh sách tổng, nhãn nguồn và nút lưu trong frontend/app/favorites/page.js, frontend/lib/favorites.js và frontend/components/FavoriteButton.jsx khi đổi ngày hoặc thử lại, bỏ phản hồi cũ và không tải danh sách định kỳ per FR-004, FR-005, FR-007, T046, T048 (partial)
- [X] T076 F3 · HIGH — Thử ngắt mạng thật trong trình duyệt thử khi PUT hoặc DELETE đang chờ phản hồi, gồm cả trường hợp máy chủ đã ghi. Trong frontend/lib/sessionGuard.js, frontend/lib/favorites.js và frontend/components/AuthProvider.jsx, giữ cảnh báo chưa xác nhận qua sự kiện offline, che dữ liệu riêng, yêu cầu tải lại để đối chiếu đúng phiên trước khi thử lại. Không tự gửi lại hoặc mang cảnh báo của A sang B per FR-007, FR-011, T046, T058 (partial)
- [X] T077 F4 · HIGH — Kiểm thử giới hạn gửi thư và đăng nhập qua Next.js trong Docker Compose với hai IP khách riêng và cùng một IP. Cấu hình đường chuyển tiếp tin cậy ở frontend/next.config.js và backend, chỉ lấy IP khách từ proxy được xác thực hoặc giới hạn nguồn, bỏ qua giá trị do khách tự khai. Kiểm tra cả ba controller đăng ký, đăng nhập và khôi phục cùng backend/src/main/java/vn/football/account/AuthLimiter.java per T027 (partial)
- [X] T078 F5 · HIGH — Bổ sung kiểm thử header HTML qua Next.js cho lịch, hồ sơ đội, chi tiết trận, yêu thích và trang xác minh hoặc đặt lại. Mở rộng chống nhúng trong frontend/next.config.js tới các trang có hộp tài khoản và thao tác riêng, giữ chính sách riêng của trang nhận liên kết và kiểm tra hồi quy trang công khai per T016, T034, T035 (partial)
- [X] T079 F6 · HIGH — Mở rộng frontend/tests/e2e/account.spec.js qua Shell và Mailpit cho đăng ký trùng, sai mật khẩu, đăng nhập trước xác minh, gửi lại và chỉ mở liên kết rồi đóng. Xác nhận tài khoản chưa đổi khi chưa gửi biểu mẫu, phiên chỉ cấp sau đăng nhập hợp lệ, không lưu thư hay token vào trace per US1/AC6–8, T025, T036 (partial)
- [X] T080 F7 · MEDIUM — Bổ sung vào backend/src/test/java/vn/football/account/MailWorkerIT.java ca hai worker tranh cùng việc qua MailWorker, bộ gửi thư báo lỗi hoặc quá hạn và dừng sau khi gửi trước khi ghi nhận. Kiểm tra mã cũ khi gửi lại thất bại, thu hồi lease và phản hồi muộn không thay mã mới per T022, T029 (partial)
- [X] T081 F8 · MEDIUM — Sửa frontend/tests/e2e/privacy.spec.js để đo từ mốc thu hồi có thể đối chiếu hoặc dùng cận trên từ trước yêu cầu đặt lại. Kiểm tra cả hàng và liên kết riêng trên trang yêu thích ngoài email và dấu lưu, kể cả khi kiểm tra phiên bị treo. Ghi lại bốn thời gian và phương pháp trong specs/002-restrict-favorites/acceptance.md per FR-006, SC-003, T054, T060 (partial)
- [X] T082 F9 · MEDIUM — Tăng độ chặt của scripts/test-favorites-load.js bằng cách đối chiếu tập ID đội và trận ban đầu của từng tài khoản sau tải, kiểm tra kết quả ngày đã biết có trận, đúng nguồn lưu và không trùng. Tách kiểm tra khỏi thời gian đo, chạy lại trên dữ liệu cô lập và ghi p95 từng tuyến trong specs/002-restrict-favorites/acceptance.md per FR-005, T062, T070 (partial)


## Phase 8: Convergence

- [X] T083 F10 · HIGH — Viết kiểm thử hai tab chung cookie trong frontend/tests/e2e/privacy.spec.js, giữ phản hồi đăng xuất A sau khi máy chủ thu hồi A, đăng nhập B ở tab khác rồi mới trả phản hồi A. Sửa backend/src/main/java/vn/football/account/LoginController.java và frontend/lib/sessionGuard.js để phản hồi cũ không làm mất cookie của B, xác nhận lại phiên khi có sự kiện đổi tài khoản trong lúc chờ. Kiểm tra A bị từ chối, B vẫn đọc được danh sách của mình sau tải lại và đăng xuất thông thường vẫn dọn phiên per FR-006, FR-008, T055, T074 (partial)
- [X] T084 F11 · HIGH — Bổ sung ca hai thiết bị trong frontend/tests/e2e/favorites.spec.js cho lưu và bỏ lưu xen giữa GET tổng và GET theo ngày khi đổi ngày hoặc thử lại. Trong frontend/app/favorites/page.js, frontend/lib/favorites.js và backend/src/main/java/vn/football/favorites/ nếu cần, bảo đảm danh sách tổng, nguồn lưu và nút thao tác phản ánh cùng trạng thái. Khi phát hiện khác biệt, đối chiếu có giới hạn hoặc báo cần tải lại trước khi cho ghi, không tải nền định kỳ per FR-004, FR-005, FR-007, T075 (partial)
- [X] T085 F12 · MEDIUM — Sửa scripts/test-auth-proxy.js để phân biệt nhóm theo IP kết nối với nhóm theo header tự khai. Dùng cùng một giá trị tự khai cho hai khách khác IP rồi thay đổi giá trị ở một khách, đối chiếu riêng từng mức tăng mail-ip và login-ip với nguồn thực. Kiểm tra phép thử phát hiện cả trường hợp gộp chung và trường hợp tin nhầm header, không ghi địa chỉ hoặc bí mật vào log per T027, T077 (partial)
- [X] T086 F13 · MEDIUM — Tách ca đăng ký trùng tài khoản đã xác minh trong frontend/tests/e2e/account.spec.js với email thử còn hạn mức và đã hết khoảng chờ gửi. Xác nhận thông báo chung, không cấp phiên mới và mật khẩu cũ vẫn dùng được. Thêm kiểm thử backend/src/test/java/vn/football/account/RegistrationContractIT.java xác nhận nhánh đăng ký trùng thực sự được gọi mà không thay chủ, mật khẩu hoặc tạo việc xác minh mới per US1/AC6, FR-008, T025, T079 (partial)
