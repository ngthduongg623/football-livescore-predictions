# Implementation Plan: Tài khoản và danh sách yêu thích

Nhánh `main` · 29/12/2026 · [Đặc tả 002](spec.md) · [Phạm vi P3 của 001](../001-track-football/spec.md)

## Summary

Thêm tài khoản vào ứng dụng hiện tại. Khách vẫn xem được mọi nội dung P1–P2.
Chỉ chủ tài khoản đã xác minh email và đăng nhập mới được xem dấu lưu, lưu hoặc
bỏ lưu. Mỗi tài khoản có một danh sách trên các thiết bị dùng cùng môi trường.
Đọc lại khi đăng nhập, mở hoặc tải lại trang. Không tự gửi thao tác ngoại tuyến.

## Technical Context

| Thành phần | Quyết định |
|---|---|
| Nền tảng | Java 21, Spring Boot 4.2.1 theo pom, MVC, JDBC, Flyway, PostgreSQL 19.0 |
| Phụ thuộc mới | Spring Security, OAuth2 Resource Server và JOSE cho JWT, Spring Mail, Bouncy Castle cho Argon2id, Spring Security Test. Dùng BOM của Boot khi có |
| Giao diện | Node 24, Next.js 16 App Router, React 19, JavaScript. Vite phục vụ Vitest |
| Vận hành | Web cùng nguồn qua Next.js, Docker Compose Linux trên Docker Desktop hoặc máy chủ. Mailpit cục bộ, Amazon SES SMTP khi triển khai |
| Kiểm thử | Maven verify, JUnit, MockMvc, Testcontainers PostgreSQL, Vitest, Playwright Chromium, Node test |
| Quy mô thử | 100 tài khoản, mỗi tài khoản 20 đội và 100 trận, 20 người đồng thời. Mục tiêu đề xuất p95 dưới 500 ms cho đọc ngày và ghi một mục trong 5 phút sau làm nóng, đo riêng từng tuyến và ghi cấu hình máy |
| Ràng buộc | Không thêm dịch vụ nhận dạng độc lập, không lưu JWT trong JavaScript. Không tự đăng nhập sau xác minh hay tự lưu sau đăng nhập. Không chia sẻ phiên giữa môi trường |

### Dữ liệu bóng đá và phạm vi

Dùng lại dữ liệu đã công bố của Premier League, La Liga, Serie A, Bundesliga và Ligue 1.
Demo dùng mẫu có nhãn. Free đọc kho lịch sử 2023/24 và 2024/25. Real theo mùa hiện tại
và liền trước của 001 (dự kiến 2026/27 và 2025/26 tại thời điểm lập kế hoạch).
Giữ [lịch nhập 001](../001-track-football/plan.md) theo quyền nguồn, lịch và bảng mỗi giờ,
cầu thủ hằng ngày, đối soát mùa trước hằng tuần. Free theo lần nhập kho, tối đa
100 lượt/ngày. Yêu thích phát sinh 0 lượt gọi API-Football. Không thêm thống kê,
không suy diễn dữ liệu thiếu. Giữ nhãn nguồn, mốc xác nhận, null, stale và lỗi
503 theo [hợp đồng 001](../001-track-football/contracts/api.md). Không lưu lượt mô phỏng.

## Constitution Check

| Nguyên tắc | Trước nghiên cứu | Sau thiết kế và cách nghiệm thu |
|---|---|---|
| I. Định danh | Đạt, dùng danh mục hiện có | Đạt, khóa ngoại theo môi trường. Thử trùng tên, nhập lại và đổi ngày |
| II. Cập nhật | Đạt, không tạo luồng trực tiếp mới | Đạt, tái dùng lịch. Chạy lại mô phỏng mỗi 10 giây, 20/20 thay đổi trong 30 giây, cảnh báo quá 120 giây, mất mạng, bản cũ, trùng và hủy bàn |
| III. Số liệu | Đạt, không thêm phép tính thể thao | Đạt, đối chiếu số 0 và thiếu dữ liệu, giữ nhãn mẫu và thống kê 001 |
| IV. Ngữ cảnh | Đạt, tra cứu công khai | Đạt, thử ngày, múi giờ, bộ lọc, vị trí, tiêu điểm và trạng thái bằng chữ sau đăng nhập hoặc quay lại |
| V. Bất thường | Đạt, có đầu vào tái lập | Đạt, hai phiên, thư lỗi, đồng hồ cố định, xung đột và phản hồi muộn trong [hướng dẫn kiểm tra](quickstart.md) |

Hai lượt đánh giá đều đạt ở mức thiết kế. Chưa nghiệm thu mã nguồn. Không cần ngoại lệ.

## Project Structure

### Documentation (this feature)

- [Nghiên cứu và quyết định](research.md)
- [Mô hình và giao dịch](data-model.md)
- [Hợp đồng HTTP và giao diện](contracts/api.md)
- [Docker và kiểm chứng](quickstart.md)

### Source Code (repository root)

```text
backend/pom.xml
backend/src/main/java/vn/football/
  security/       cấu hình chuỗi lọc, JWT, CSRF, phiên
  account/        đăng ký, xác minh, khôi phục, gửi thư
  favorites/      quyền sở hữu, chọn đội và trận, lọc lịch
backend/src/main/resources/{application.yml,db/migration/}
backend/src/test/java/vn/football/
frontend/app/{layout.js,favorites/,auth/,matches/,teams/}
frontend/components/{Shell.jsx,Schedule.jsx,MatchDetail.jsx,MatchCard.jsx}
frontend/lib/{api.js,navigation.js,privateApi.js}
frontend/tests/e2e/
compose.yaml, compose.free.yaml, compose.real.yaml, compose.test.yaml, compose.production.yaml
```

Các thư mục chức năng, privateApi và lớp cấu hình production là phần dự kiến bổ sung.
Giữ một backend và một frontend. Không nhân bản lịch hoặc thay đổi cấu trúc phản hồi 001.

## Trình tự triển khai và điều kiện chuyển bước

1. Phase 1 cô lập Compose trước đường cơ sở. Viết ca quyền khách trước khi thêm
   Security, thêm chuỗi lọc tối thiểu cùng dependency. Chỉ chuyển Phase 2 khi
   health, tra cứu, mô phỏng và Docker Demo xanh. Phase 2 kiểm thử migration V9,
   cookie, CSRF và JWT qua bộ lọc thật, giữ coverage không web.
2. US1, FR-001–003/008–010. Từ Shell kiểm tra đăng ký bằng email, đặt mật khẩu
   khi xác minh, gửi lại, đăng nhập, đăng xuất và khôi phục qua Mailpit.
   Kiểm tra tranh chấp nhiều worker theo [vòng đời mã](data-model.md#vòng-đời).
   Nghiệm thu riêng phần tài khoản, chưa đòi hỏi nút lưu hoặc danh sách.
3. US2, FR-002–005/007/011, SC-001/002/005. TDD thao tác độc lập, lịch theo ngày,
   nút lưu và màn hình yêu thích, gồm lựa chọn trực tiếp ngoài ngày đang xem.
   Hoàn tất các bước lưu của US1 tại đây. Đối chiếu hai thiết bị, 8 thay đổi và lỗi mạng.
4. US3, FR-002/006/010, SC-003/006. TDD đổi người, thu hồi phiên, trang cũ,
   lỗi đồng thời, giới hạn 30 giây trên mọi trang theo FR-006, lịch sử trình duyệt và 10 vòng A → khách → B → A.
5. Chạy lại toàn bộ bộ thử 001 và 002, kiểm tra ba chế độ, khả năng khôi phục,
   tải và thư môi trường thử. Ghi bằng chứng riêng cho 002. Đo SC-004 với 10 người
   thật, ít nhất 9 người hoàn tất trong 60 giây. T120 và T121 của 001 vẫn mở.

Mỗi bước bắt đầu bằng kiểm thử thất bại đúng lý do, sửa tối thiểu, chạy lại rồi
tái cấu trúc khi đã xanh. Chặn phát hành nếu lộ dữ liệu, sai quyền, mất mục đã lưu,
hồi quy P1–P2 hoặc chưa có bằng chứng nghiệm thu 002.
