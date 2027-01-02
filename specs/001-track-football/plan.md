# Implementation Plan: Theo dõi và phân tích kết quả bóng đá

**Branch**: `001-track-football` (mã tính năng Spec Kit, nhánh Git hiện tại `main`) | **Date**: 2026-12-30 | **Spec**: [spec.md](spec.md)

**Input**: [Đặc tả đã làm rõ ngày 2026-12-26](spec.md#clarifications) và yêu cầu
chuyển nguồn dữ liệu thật từ API-Football sang Highlightly.

## Summary

**Phạm vi thay đổi.** Chuyển Real và kiểm tra coverage sang Highlightly.
Giữ Demo, kho Free lịch sử 2023/24–2024/25, tính tương thích API đọc và quyền truy cập của 002.
Đây là thiết kế trước triển khai. Chưa đủ bằng chứng để bật đồng bộ thật.

Bản đầu triển khai P1 và P2 cho người xem tiếng Việt không cần đăng nhập.
Người dùng tra lịch, kết quả, bảng xếp hạng, diễn biến, thống kê, hồ sơ và phong độ
bằng dữ liệu thật. Từ lịch có thể mở kịch bản mô phỏng, xem tỷ số và chạy lại.
Yêu thích thuộc P3. Dự đoán, chấm điểm cầu thủ và thông báo đẩy nằm ngoài đợt này.

Next.js dựng ứng dụng React viết bằng JavaScript. Vite xử lý các mô-đun khi chạy
Vitest. Spring Boot đồng bộ Highlightly theo đợt, kiểm tra dữ liệu trước khi công bố
trên PostgreSQL 19 và phục vụ truy vấn qua API. Danh sách và chi tiết
mô phỏng dùng cùng trạng thái trong trình duyệt, lấy từ kịch bản chỉ đọc.
Hai luồng có đường dẫn và định danh riêng.

## Technical Context

| Thành phần | Lựa chọn |
|---|---|
| Language/Version | JavaScript với JSX, Node.js 24.15+ dòng 24, Java 21, SQL |
| Primary Dependencies | Next.js 16 App Router, React 19, Spring Boot 4.2.x, Spring MVC, RestClient, Spring JDBC và Flyway |
| Storage | PostgreSQL 19 với ảnh `postgres:19.0` dùng chung cho Compose và Testcontainers. Hai cơ sở dữ liệu `football` và `football_demo` tách biệt. Tệp JSON cho kịch bản, bộ nhớ trình duyệt cho từng lần chạy |
| Testing | Vite và Vitest, React Testing Library, jsdom, Playwright. JUnit Jupiter, MockMvc, Testcontainers PostgreSQL |
| Target Platform | Trình duyệt máy tính và điện thoại, giao diện tiếng Việt. Phát triển trên Windows với Maven Wrapper, npm và Docker Compose |
| Project Type | Ứng dụng web trong một repo với frontend và backend độc lập khi dựng |
| Performance Goals | Cập nhật mô phỏng mỗi 10 giây, cả hai màn hình phản ánh 20/20 thay đổi trong tối đa 30 giây sau khi nhận. Báo mất kết nối ngay, trễ khi quá 120 giây |
| Constraints | Khóa nguồn chỉ ở backend. Giữ dữ liệu cuối khi đồng bộ lỗi. Phân biệt thiếu với 0, nhãn mô phỏng bằng chữ. Giữ đúng múi giờ và bộ lọc |
| Scale/Scope | Premier League, La Liga, Serie A, Bundesliga, Ligue 1. Mùa hiện tại và liền trước của mỗi giải. FR-001–012 trong phạm vi P1 và P2, SC-001–006 |

### Điều kiện triển khai

- **Lược đồ dữ liệu.** Chạy kiểm thử Flyway và JDBC trên PostgreSQL 19 trước
  khi nhập thật. Cùng một bộ migration phải tạo được lược đồ cho cả hai cơ sở
  dữ liệu và giữ dữ liệu khi khởi động lại. [Kiểm tra tích hợp](quickstart.md)
- **Dữ liệu thật.** [Kiểm tra ngày 29/12](research.md#quyền-truy-cập-cho-hai-mùa)
  xác nhận đọc được lịch và bảng của 5 giải trong 2025/26 và 2026/27.
  Chỉ chuyển sau khi [coverage](contracts/highlightly.md) đạt 10/10, chứng minh
  biên mùa, sút trúng đích, hồ sơ và phạm vi đội hình. Giữ bản hiện hành khi thiếu.

### Luồng xử lý

1. Trình duyệt xác định ngày theo múi giờ thiết bị. Next.js chuyển tiếp yêu cầu
   cùng nguồn từ `/api/v1` tới Spring Boot. Các trang đọc bản đã công bố từ
   PostgreSQL. Tác vụ đồng bộ chạy độc lập với số lượt tra cứu.
2. Chạy theo [ngân sách BASIC](research.md#lịch-hạn-mức-và-độ-tin-cậy).
   Đồng bộ lịch và bảng mùa hiện tại hằng ngày, mùa trước hằng tuần.
   Chia chi tiết trận và hồ sơ thành nhiều đợt. Giữ dữ liệu cũ khi lỗi.
3. Trước khi nhập hàng loạt, dùng hồ sơ `coverage` kiểm tra quyền và độ phủ
   thực tế. Mỗi cặp giải và mùa phải có lịch, kết quả, bảng, một trận có diễn biến
   cùng hai số sút trúng đích (tổng sút có thể null) và một hồ sơ có số lần ra sân
   cùng số bàn, kèm bằng chứng đăng ký hoặc đội hình hai đội của trận mẫu
   theo FR-010. Nếu thiếu,
   báo rõ cặp và trường thiếu. [Quy trình kiểm chứng](research.md)
4. Người xem mở “Mô phỏng”, chọn và chạy kịch bản. Dịch vụ trả trạng thái theo
   giây đã trôi qua. Giao diện kiểm tra mã lần chạy, phiên bản và mốc xác nhận
   trước khi thay đổi cả danh sách và chi tiết. Chạy lại tạo phiên mới.

### Trình tự chuyển nguồn

| Thứ tự | Thay đổi và điều kiện hoàn tất |
|---|---|
| 1 · Chuẩn bị (FR-001, 007, 010, 012) | Chuyển mẫu đã loại bí mật thành dữ liệu kiểm thử cố định. Tách hợp đồng Java trả dữ liệu chuẩn hóa khỏi FootballClient và ArchiveClient. |
| 2 · Lưu trữ và thăm dò (FR-001, 005, 009) | Thêm migration và ánh xạ ID theo [mô hình](data-model.md). Bỏ phụ thuộc hằng PROVIDER và mã giải cũ trong Competition, ImportPublisher, ScheduleRepository, SelectionRepository và các truy vấn liên quan. Thử nâng cấp DB có mục yêu thích. Cấp đợt ACTIVE bằng mẫu riêng của DB kiểm thử trước US1. Sau khi có ngân sách và HighlightlyClient, T143–T144 chỉ thăm dò, không cấp quyền đồng bộ. |
| 3 · Nhập và đọc (US1–4) | Chuyển lần lượt danh mục và lịch, chi tiết, bảng, đội hình và hồ sơ. Kiểm thử từng bộ nhập với mẫu chuẩn hóa, giữ phong độ và mô phỏng. SyncScheduler tính lượt theo từng yêu cầu thực tế kể cả khi một lần lấy chi tiết đã đủ sự kiện và thống kê. |
| 4 · Vận hành | Đổi khóa Real trong cấu hình Spring, .env.example và compose.real.yaml sang HIGHLIGHTLY_API_KEY qua Docker secret. Kiểm tra cả production, script kiểm thử secrets và README. API_FOOTBALL_KEY chỉ cấp cho trình tải Free. Không yêu cầu khóa thật trong CI. |
| 5 · Chuyển và hoàn tác | Sau US1–4, CoverageRunner dùng chung bộ chuẩn hóa và xác thực với từng bộ nhập. Giữ REAL_SYNC_ENABLED tắt mặc định. Đối chiếu báo cáo mới, nhập vùng tạm, kiểm tra đủ dữ liệu và ID trước khi công bố nguyên tử. Chạy [kiểm chứng](quickstart.md) trên bản sao DB, thử hoàn tác trước khi chuyển thật. Nếu sai ID, trộn nguồn hoặc mất liên kết thì dừng ghi, quay về bản trước và đối chiếu lại. |

T144 ghi riêng khả năng lấy tổng sút trực tiếp và danh sách đăng ký từng mùa
theo [quy tắc nguồn](contracts/highlightly.md). Tổng sút và chứng từ đầy đủ là tùy chọn. T166 kiểm tra đầy đủ sau khi
có các bộ nhập. T169 chỉ chạy trên bản sao khi T166 đạt và bằng chứng còn hạn.
Giữ API đọc tương thích bằng trường tùy chọn `meta.unconfirmedLeagueIds` cho
ngày chưa có lịch xác nhận. Giữ nguyên ID, tuyến và hành vi của Demo, Free.

## Constitution Check

Đối chiếu [nguyên tắc 1.0.0](../../.specify/memory/constitution.md) trước nghiên
cứu và sau thiết kế. Kết quả dưới đây áp dụng cho thiết kế. Nghiệm thu ứng dụng
cần bằng chứng từ kiểm thử và dữ liệu thật.

| Nguyên tắc | Trước Phase 0 | Sau Phase 1 và cách xác minh |
|---|---|---|
| I. Định danh và nguồn | Đạt, tách phạm vi thật và mẫu | Đạt. Khóa nguồn ổn định, khóa ghép đội và mùa, lịch sử nhập. Thử trùng tên, chuyển đội và nhập lại |
| II. Tỷ số mới nhất | Đạt, có ngưỡng 30 và 120 giây | Đạt. Kiểm tra phiên, bản trùng, cũ, đính chính, thời gian xác nhận và phục hồi theo SC-002–003 |
| III. Số liệu kiểm chứng được | Đạt, đã có ngưỡng dữ liệu thật | Đạt. Kiểm tra 10 cặp, 0 và null, hai đội cùng trận, phong độ năm trận và tỷ số luân lưu theo SC-004–006 |
| IV. Ngữ cảnh người xem | Đạt, lịch và chi tiết dùng cùng múi giờ | Đạt. Tuyến và lịch sử giữ ngày, giải, bảng, vị trí. Kiểm tra nhãn chữ, trận qua nửa đêm và bộ lọc thay đổi |
| V. Tình huống bất thường | Đạt, có kịch bản độc lập | Đạt. Đồng hồ giả, đảo thứ tự, thiếu dữ liệu, lỗi đồng bộ giữa trang và kiểm thử qua trình duyệt được mô tả trong quickstart |

**Kết luận sau thiết kế.** Không cần ngoại lệ. Nguyên tắc I được kiểm tra thêm
bằng chuyển và hoàn tác ID. Nguyên tắc III chặn tự suy diễn tổng cú sút.
Nguyên tắc V bổ sung thử hết hạn mức và lệch offset. Các ngưỡng của II chỉ
áp dụng mô phỏng. Giữ điều hướng IV qua cùng ID và API đọc.

## Project Structure

### Documentation (this feature)

- [spec.md](spec.md) và [checklists/requirements.md](checklists/requirements.md) ghi phạm vi đã chốt.
- [research.md](research.md) ghi lựa chọn kỹ thuật, nguồn, phương án thay thế và hạn mức.
- [data-model.md](data-model.md) mô tả quan hệ, ràng buộc và chuyển trạng thái.
- [contracts/api.md](contracts/api.md) và [contracts/ui.md](contracts/ui.md) quy định API và điều hướng.
- [quickstart.md](quickstart.md) mô tả thiết lập và cách kiểm chứng SC-001–006.

### Source Code (repository root)

Cấu trúc dự kiến khi triển khai.

```text
frontend/
├── app/                         # Lịch, matches, simulations, leagues, search, teams, players
├── components/                  # Thẻ trận, thống kê, bảng, trạng thái tải và lỗi
├── lib/                         # API, múi giờ, điều hướng, cập nhật mô phỏng
├── tests/                       # unit, component, e2e
├── next.config.js
├── vitest.config.js
└── package.json
backend/
├── pom.xml
├── mvnw.cmd
├── src/main/java/vn/football/
│   ├── catalog/                 # Giải, mùa, đội, cầu thủ và tìm kiếm
│   ├── matches/                 # Lịch, kết quả, diễn biến, thống kê và phong độ
│   ├── standings/
│   ├── ingestion/               # Highlightly, kho Free, kiểm tra độ phủ và đồng bộ
│   └── simulation/              # Đọc kịch bản và dựng trạng thái
├── src/main/resources/
│   ├── db/migration/
│   └── scenarios/
└── src/test/                    # Kiểm thử đơn vị, hợp đồng và tích hợp
compose.yaml                     # PostgreSQL 19, volume football_pg19
db/init/                         # Tạo football_demo khi khởi tạo volume trống
.env.example                     # Tên biến và giá trị mẫu
```

**Structure Decision**: Một dịch vụ Java tổ chức theo nghiệp vụ. Tách việc gọi nguồn
khỏi truy vấn người dùng. Next.js điều phối giao diện và điều hướng. Vite xử lý
module kiểm thử qua Vitest. Dùng một bộ quy tắc cho cả bản dựng và kiểm thử
về múi giờ, mô phỏng và cách hiển thị dữ liệu thiếu.

## Complexity Tracking

Giữ một backend. Ánh xạ ID và vùng tạm cần thiết để tránh hỏng liên kết
và trộn hai nguồn. [T133–T169](tasks.md#highlightly) đã phân rã phần thay đổi.
Bắt đầu bằng mẫu cố định và thăm dò nguồn. Chỉ kết luận đủ điều kiện
chuyển sau khi có bằng chứng thực nghiệm theo [quickstart](quickstart.md).
