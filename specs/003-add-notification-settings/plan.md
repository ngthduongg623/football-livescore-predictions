# Implementation Plan: Thông báo, ưu tiên yêu thích và Cài đặt

**Branch** — Git hiện tại là main. Spec Kit nhận diện 003-add-notification-settings qua .specify/feature.json.
**Date** — 2026-12-31
**Input** — [Đặc tả 003 sau năm quyết định làm rõ](spec.md)

## Summary

Mở rộng tính năng yêu thích của 002 cho giải đấu. Dùng cùng quy tắc xác định trận liên quan để ưu tiên danh sách và chọn người nhận. Từ thay đổi được xác nhận, ghi tin cá nhân và lượt gửi trong cùng giao dịch. Tách công tắc đẩy của thiết bị khỏi 10 tùy chọn theo tài khoản. Khách chỉ nhận một bản tin tổng hợp theo giờ chọn. Mọi người dùng được Cài đặt, mặc định Light và phông tiếng Việt đóng gói cùng ứng dụng.

## Technical Context

| Hạng mục | Quyết định |
|---|---|
| Language/Version | Java 21, JavaScript, Node 24.15 đến dưới 25 |
| Primary Dependencies | Spring Boot 4.2.1, MVC, Security, JDBC, Flyway, Next.js 16 App Router, React 19.2. Bổ sung thư viện Web Push Java hỗ trợ VAPID và service worker |
| Storage | PostgreSQL 19 cho tài khoản, sự kiện, đăng ký và hàng đợi. Lưu giao diện theo trình duyệt |
| Testing | Maven Wrapper, JUnit và Testcontainers PostgreSQL, Vitest, Playwright, thiết bị nhận đẩy thật và đánh giá người dùng |
| Target Platform | Web qua Docker Compose, Next.js chuyển tiếp /api/v1. HTTPS cho đẩy ngoài môi trường localhost |
| Project Type | Ứng dụng web hiện có, dùng tiến trình nền của backend và cơ sở dữ liệu hiện tại |
| Performance Goals | Poll màn hình hoạt động mỗi 10 giây, đồng bộ trong 30 giây sau khi nhận thay đổi. Kiểm tra lịch gửi mỗi 5 giây. Ít nhất 19/20 lượt mỗi nhóm đến thiết bị trong 60 giây |
| Constraints | Chỉ sử dụng dữ liệu được xác nhận. Cảnh báo ngay khi mất kết nối hoặc quá 120 giây chưa xác nhận lại dữ liệu trực tiếp. Không mở rộng quyền ghi dữ liệu bóng đá của web production |
| Scale/Scope | 3 loại yêu thích, 10 loại sự kiện, 2 kênh, 30 ngày lịch sử. Phân trang 20 tin. Đo tải khi nhiều tài khoản theo cùng giải trước khi chọn kích thước lô gửi |

### Nguồn, mùa giải và giới hạn

Premier League, La Liga, Serie A, Bundesliga và Ligue 1 theo danh mục 001. Demo dùng bộ mẫu có ngày 28/12/2026, giữ nhãn và cách ly mô phỏng. Free dùng kho API-Football 2023/24 và 2024/25. Real dùng Highlightly mùa hiện tại và trước đó tùy quyền truy cập. Không tạo tin từ việc nạp dữ liệu quá khứ. Không bổ sung thống kê thi đấu. Số liệu và diễn biến chỉ có cho một số trận, hiển thị “Chưa có dữ liệu” khi thiếu.

Bộ đồng bộ Real hiện tại không đủ cho diễn biến trực tiếp. Thêm lượt kiểm tra trận đang hoạt động mỗi 60 giây khi hạn mức cho phép. Tách chỉ số chậm nguồn khỏi thời gian xử lý nội bộ. Xác minh mẫu quyết định phạt đền độc lập trước khi nghiệm thu đầy đủ trên Real. Chi tiết trong [nghiên cứu](research.md).

### Điều kiện nghiệm thu

- Áp dụng cửa sổ tổng hợp, đặt lại mốc sau đăng xuất và ví dụ FR-009 trong [đặc tả](spec.md). Chốt thao tác đọc tất cả tại máy chủ dưới khóa cấp thứ tự. Dùng mã thao tác theo phiên khi thử lại.
- Trong phép thử tải hỗ trợ SC-004, ít nhất 95% lượt vào hàng đợi trong 5 giây, bàn giao trước giây 40 kể cả thử lại, hiển thị trong 60 giây. Đo tải theo [quickstart](quickstart.md) mục 9, đo thiết bị riêng.
- SC-003 gồm kiểm tra giao diện tại US1 và đẩy tại US2. Báo riêng SC-007 trên bộ kiểm thử và Real. Không công bố Real đạt nếu thiếu bằng chứng cho bất kỳ loại nào.

## Constitution Check

| Nguyên tắc | Trước nghiên cứu | Sau thiết kế và cách xác minh |
|---|---|---|
| I. Đúng đối tượng | Đạt theo phạm vi 001/002 | Đạt. Khóa theo ID, lưu nguồn, mùa và vòng. SC-001 thử giải trùng tên |
| II. Mới nhất đã xác nhận | Đạt với mốc FR-007 | Đạt về thiết kế. So sánh phiên bản cùng nguồn, chấp nhận sửa giảm tỷ số. SC-002 đo 30 giây và thử mất kết nối |
| III. Kiểm chứng được | Đạt theo ví dụ FR-009 | Đạt. Đếm tin chưa đọc còn hạn theo tài khoản, 25 tin đọc một còn 24. Bản tin đếm trận kết thúc riêng biệt, hai bản sửa cùng trận vẫn tính một trận |
| IV. Giữ ngữ cảnh | Đạt, cùng giờ Việt Nam | Đạt. Điểm neo theo phiên, kiểm tra quay lại, nhãn chữ và hai giao diện theo SC-005/006 |
| V. Trường hợp bất thường | Đạt, có kịch bản độc lập | Đạt. Kiểm tra lặp, đảo thứ tự, chặn quyền, hết phiên, lỗi lưu, lịch đổi và đồng thời trong quickstart |

Đây là đánh giá thiết kế. Các tiêu chí thực nghiệm vẫn cần chạy sau triển khai. Không có ngoại lệ hiến chương.

## Project Structure

### Documentation (this feature)

- [research.md](research.md) ghi các lựa chọn, lý do và phương án đã xét.
- [data-model.md](data-model.md) mô tả quan hệ, thời hạn và cạnh tranh.
- [contracts/api.md](contracts/api.md) và [contracts/ui.md](contracts/ui.md) quy định API và giao diện.
- [quickstart.md](quickstart.md) hướng dẫn chạy và nghiệm thu SC-001 đến SC-007.

### Source Code (repository root)

~~~text
backend/src/main/java/vn/football/
  favorites/ security/ account/    mở rộng 002 và quản lý phiên
  ingestion/ matches/              xác nhận thay đổi, đồng bộ nguồn
  notifications/                   hộp tin, tùy chọn, lịch và gửi đẩy (mới)
backend/src/main/resources/db/migration/
backend/src/test/java/vn/football/
frontend/app/                      layout, CSS, favorites, search, leagues
  notifications/ settings/         hai trang mới
frontend/components/               Shell, Schedule và nút yêu thích
frontend/lib/                      privateApi, sessionGuard, favorites, navigation
frontend/public/                   sw.js và phông chữ kèm giấy phép
frontend/tests/                    unit, component, e2e
frontend/Dockerfile                đưa public vào bản standalone
compose.yaml                       cấu hình tiến trình gửi và bí mật theo môi trường
~~~

**Structure Decision** — Duy trì ranh giới backend và frontend hiện tại. Chạy thử trên cả Demo, Free và Real cô lập. Kiểm tra quyền của vai trò nhập và vai trò web cho bảng mới ở từng môi trường.

## Trình tự triển khai và điều kiện chuyển bước

1. **Nền tảng và dữ liệu**. Chốt mẫu biến đổi cho 10 loại và viết kiểm thử thất bại trước. Tạo migration, quyền tối thiểu, đồng hồ kiểm thử, đường xuất bản mẫu và bộ nhận push giả. Xác minh nâng cấp từ V16 giữ nguyên tài khoản và yêu thích. Thử trước đường truyền Web Push trên thiết bị thật.
2. **US1 ưu tiên danh sách, FR-001–003**. Mở rộng FavoritesController, FavoritesService, SelectionRepository và FavoriteScheduleRepository sang ba loại. Giữ giao dịch đọc nhất quán. Bổ sung leagueIds vào sameSelections, lọc rồi phân nhóm trong Schedule, tìm kiếm và danh sách yêu thích. Chỉ chuyển bước khi đủ 7 tổ hợp SC-001.
3. **US1 hộp tin, FR-004–007/013/014**. Kết nối xuất bản lịch và chi tiết, nhắc trước trận, định tuyến theo tài khoản, hết hạn, tùy chọn và bộ đếm. Mở rộng đồng bộ SecurityConfig, lọc phiên, danh sách đường dẫn privateApi và kiểm tra viewId. Hoàn thiện chuông và /notifications. Xác minh SC-002/003 khi đẩy đang tắt.
4. **US2 đẩy và Cài đặt, FR-008/009/011/014**. Sau bước 1 có thể làm đăng ký thiết bị và bản tin khách. Ghép với bước 3 để gửi tin cá nhân, xử lý đăng xuất, lỗi quyền và thử lại. Kiểm tra SC-004/007. Tách cấu hình VAPID khỏi khóa đăng nhập.
5. **US3 giao diện, FR-010–012**. Có thể làm song song sau khi chốt bố cục Cài đặt. Chuyển màu cố định sang biến CSS trên mọi trang, thay mặc định tối hiện tại bằng sáng, đóng gói phông và kiểm tra SC-005/006.
6. **Nghiệm thu và phát hành**. Chạy [ma trận kiểm thử](quickstart.md), kiểm tra độ phủ và ngân sách nguồn, theo dõi độ trễ xác nhận, tuổi hàng đợi, lượt loại trùng và lỗi gửi theo loại. Bật lần lượt hộp tin, nhắc lịch và đẩy theo môi trường. Khi có lỗi, tắt tiến trình gửi, hủy lượt hết hạn, giữ hộp tin và dữ liệu 002. Không gửi lại tin cũ khi bật lại. Cập nhật README với giới hạn đã đo.

## Complexity Tracking

Không cần ngoại lệ. Chỉ cân nhắc tách tiến trình gửi sang dịch vụ độc lập nếu đo tải cho thấy hàng đợi trong PostgreSQL không đạt SC-004.
