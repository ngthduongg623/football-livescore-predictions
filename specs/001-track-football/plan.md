# Implementation Plan: Theo dõi và phân tích kết quả bóng đá

**Branch**: `001-track-football` (mã tính năng Spec Kit, nhánh Git hiện tại `main`) | **Date**: 2026-12-27 | **Spec**: [spec.md](spec.md)

**Input**: [Đặc tả đã làm rõ ngày 2026-12-26](spec.md#clarifications) và yêu cầu
React, Vite, JavaScript, Next.js, Spring Boot, PostgreSQL 19.

## Summary

Bản đầu triển khai P1 và P2 cho người xem tiếng Việt không cần đăng nhập.
Người dùng tra lịch, kết quả, bảng xếp hạng, diễn biến, thống kê, hồ sơ và phong độ
bằng dữ liệu thật. Từ lịch có thể mở kịch bản mô phỏng, xem tỷ số và chạy lại.
Yêu thích thuộc P3. Dự đoán, chấm điểm cầu thủ và thông báo đẩy nằm ngoài đợt này.

Next.js dựng ứng dụng React viết bằng JavaScript. Vite xử lý các mô-đun khi chạy
Vitest. Spring Boot đồng bộ API-Football theo đợt, kiểm tra dữ liệu trước khi công bố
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
- **Dữ liệu thật.** Xác nhận quyền truy cập API-Football trước khi nhập hàng loạt.
  Hai mùa dự kiến 2026/27 và 2025/26 nằm ngoài phạm vi gói Free tại thời điểm
  lập kế hoạch. Dùng bộ mẫu để phát triển độc lập. Nghiệm thu dữ liệu thật cần
  báo cáo đạt 10/10 cặp và kiểm tra quyền đọc đủ trang đội hình.
  [Quyền truy cập và phương án đồng bộ](research.md#quyền-truy-cập-cho-hai-mùa)

### Luồng xử lý

1. Trình duyệt xác định ngày theo múi giờ thiết bị. Next.js chuyển tiếp yêu cầu
   cùng nguồn từ `/api/v1` tới Spring Boot. Các trang đọc bản đã công bố từ
   PostgreSQL. Tác vụ đồng bộ chạy độc lập với số lượt tra cứu.
2. Đọc lịch và bảng mùa hiện tại mỗi giờ nếu đủ hạn mức, cập nhật cầu thủ hằng
   ngày và đối soát mùa trước hằng tuần. Lấy sự kiện và thống kê sau khi kết thúc
   trận, sau 6 giờ nếu thiếu, rồi đối soát hằng ngày. Khi đủ quyền nhưng ít lượt,
   dùng nhập theo đợt và ghi rõ mốc dữ liệu. Đánh dấu dữ liệu cũ khi cập nhật lỗi.
3. Trước khi nhập hàng loạt, dùng hồ sơ `coverage` kiểm tra quyền và độ phủ
   thực tế. Mỗi cặp giải và mùa phải có lịch, kết quả, bảng, một trận có diễn biến
   cùng bốn số về cú sút và một hồ sơ có số lần ra sân cùng số bàn. Nếu thiếu,
   báo rõ cặp và trường thiếu. [Quy trình kiểm chứng](research.md)
4. Người xem mở “Mô phỏng”, chọn và chạy kịch bản. Dịch vụ trả trạng thái theo
   giây đã trôi qua. Giao diện kiểm tra mã lần chạy, phiên bản và mốc xác nhận
   trước khi thay đổi cả danh sách và chi tiết. Chạy lại tạo phiên mới.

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
│   ├── ingestion/               # API-Football, kiểm tra độ phủ và đồng bộ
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

Thiết kế tuân thủ năm nguyên tắc. Bước tiếp theo là `$speckit-tasks`. Ưu tiên
kiểm thử PostgreSQL 19 và kiểm tra độ phủ nguồn trước khi lập lịch nhập đầy đủ.
Sau đó triển khai lần lượt lịch và mô phỏng, chi tiết trận, bảng xếp hạng,
tìm kiếm và hồ sơ.
