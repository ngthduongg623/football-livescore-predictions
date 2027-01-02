# Nghiên cứu kỹ thuật cho bản theo dõi bóng đá

Cập nhật 2026-12-30 · [Đặc tả](spec.md) · [Kế hoạch](plan.md)

## 1. Giao diện và công cụ kiểm thử

**Quyết định.** Dùng Next.js 16 App Router, React và React DOM 19, JavaScript
với JSX. Dùng Node.js 24 LTS từ 24.15 cho môi trường chuẩn. Dùng lệnh
`next dev`, `next build` và `next start`. Cài Vite và `@vitejs/plugin-react`
cho Vitest qua `vitest.config.js`, dùng jsdom và React Testing Library.
Khi khởi tạo, chốt các bản tương thích trong `package-lock.json` và chạy `npm ci`
trên môi trường kiểm thử.

**Lý do.** Một cây tuyến đường dùng chung cho lịch, bảng và hồ sơ. Giao diện
mô phỏng và khôi phục vị trí cần trạng thái trình duyệt. Kiểm thử thành phần đồng bộ
và đồng hồ giả bằng Vitest. Dùng Playwright với bản dựng Next.js để kiểm tra điều
hướng và Server Components bất đồng bộ. [Cài đặt Next.js](https://nextjs.org/docs/app/getting-started/installation)
· [Next.js với Vitest](https://nextjs.org/docs/app/guides/testing/vitest)
· [Vitest](https://vitest.dev/guide/)

**Phương án đã xét.** Tách thêm một ứng dụng Vite cho mô phỏng sẽ tạo hai hệ thống
định tuyến và phải chuyển trạng thái khi người xem trở về lịch. Giữ một ứng dụng,
dùng Turbopack cho Next.js và Vite cho kiểm thử. Dùng đường dẫn cùng nguồn
`/api/v1/...` qua Next.js rewrites tới Spring Boot. [Next.js 16](https://nextjs.org/docs/app/guides/upgrading/version-16)
· [Rewrites](https://nextjs.org/docs/app/api-reference/config/next-config-js/rewrites)

## 2. Dịch vụ và lưu trữ

**Quyết định.** Spring Boot 4.2.x trên JDK 21, Maven Wrapper 3.9.x, Spring MVC,
RestClient, Spring JDBC và PostgreSQL 19. Dùng các phiên bản do Spring Boot quản lý
cho `org.postgresql:postgresql`, `spring-boot-starter-flyway`,
`org.flywaydb:flyway-database-postgresql` và `org.testcontainers:testcontainers-postgresql`.
Chốt bản vá Spring Boot trong `pom.xml`.
[Điều kiện chạy Spring Boot](https://docs.spring.io/spring-boot/system-requirements.html)
· [Quản lý phiên bản](https://docs.spring.io/spring-boot/appendix/dependency-versions/coordinates.html)
· [Khởi tạo cơ sở dữ liệu](https://docs.spring.io/spring-boot/how-to/data-initialization.html)

Dùng cùng ảnh `postgres:19.0` cho Compose và Testcontainers. Khi cập nhật bản vá
19.x, đổi đồng thời hai nơi và chạy lại kiểm thử tích hợp. Gắn volume riêng
`football_pg19` tại `/var/lib/postgresql`, để ảnh quản lý thư mục dữ liệu mặc định
`/var/lib/postgresql/19/docker`. Nếu có dữ liệu từ phiên bản chính cũ, sao lưu
và khôi phục sang volume mới rồi đối chiếu dữ liệu trước khi chuyển kết nối.
[PostgreSQL 19](https://www.postgresql.org/docs/19/release-19.html)
· [Ảnh và đường dẫn lưu trữ Docker](https://github.com/docker-library/docs/blob/master/postgres/README.md)

**Kiểm chứng tương thích.** Redgate liệt kê PostgreSQL 18 là phiên bản mới nhất
đã xác minh trên trang trình điều khiển Flyway tại ngày lập kế hoạch. Trước khi
nhập dữ liệu thật, kiểm tra tạo lược đồ trống, khởi động lại, xác thực migration
và đọc ghi qua JDBC trên PostgreSQL 19 theo [quickstart](quickstart.md).
Nếu gặp lỗi tương thích, giữ PostgreSQL 19, thử bản Flyway tương thích với cả
hai mô-đun cùng phiên bản và chạy lại toàn bộ kiểm thử trước khi chốt.
[Redgate Flyway](https://documentation.red-gate.com/flyway/reference/database-driver-reference/postgresql-database)
· [Testcontainers](https://java.testcontainers.org/modules/databases/postgres/)

**Lý do.** Một tiến trình Java có thể đồng bộ theo lịch và phục vụ truy vấn cục bộ.
JDBC cho phép xác định rõ khóa ghép khi cập nhật và thứ tự bảng chính thức. Giao dịch
ngắn công bố từng tập dữ liệu hoàn chỉnh sau khi tải đủ trang. Truy vấn theo ngày
dùng hai mốc nửa đêm địa phương liên tiếp chuyển thành UTC, tránh giả định một ngày
luôn có 24 giờ. [PostgreSQL INSERT](https://www.postgresql.org/docs/19/sql-insert.html)
· [Kiểu ngày giờ](https://www.postgresql.org/docs/19/datatype-datetime.html)

**Phương án đã xét.** Tách dịch vụ đồng bộ độc lập chỉ cần khi tải ảnh hưởng tới
truy vấn. Tính lại bảng xếp hạng từ kết quả có thể sai khi bằng điểm hoặc bị trừ điểm.
Giữ nguyên thứ tự, điểm và thời gian công bố của nguồn.

## 3. Nguồn dữ liệu thật và chi phí đồng bộ

### Quyền truy cập cho hai mùa

**Quyết định.** Chọn [Highlightly Football API](https://highlightly.net/football-api/documentation/)
cho Real và coverage. Giữ kho Free lịch sử độc lập. Loại phương án tự chuyển về
API-Football khi lỗi vì khác ID, phạm vi mùa và định nghĩa chỉ số.

**Bằng chứng 29/12/2026.** BASIC trả lịch, bảng và một trận kết thúc cho mỗi cặp.
Số trận là `pagination.totalCount`. Đã lấy trang đầu và thêm offset 200 cho 2026/27.
Mẫu trong `backend/target/highlightly-check/` có thể mất khi chạy clean.

| Giải | ID | 2025/26 | 2026/27 | Đội mỗi bảng |
|---|---:|---:|---:|---:|
| Premier League | 33973 | 380 | 340 | 20 |
| La Liga | 119924 | 380 | 340 | 20 |
| Serie A | 115669 | 380 | 340 | 20 |
| Bundesliga | 67162 | 308 | 279 | 18 |
| Ligue 1 | 52695 | 308 | 270 | 18 |

**Lý do.** Truy cập được hai mùa trên cùng gói. Lịch tương lai còn thiếu,
có thể có play-off. Danh mục chỉ xác nhận năm. Khi thiếu biên mùa, dùng
cấu hình ngày từ lịch chính thức kèm URL, múi giờ và thời điểm xác minh.
Thiếu bằng chứng thì chặn công bố. Không lấy trận cuối trang làm ngày hết mùa.

### Kiểm tra trước khi nhập hàng loạt

**Quyết định.** Đánh giá riêng từng tiêu chí theo [hợp đồng nguồn](contracts/highlightly.md).

- FR-007. Cả 10 trận có sự kiện và sút trúng đích hai đội, thiếu tổng trực tiếp.
  Với Fiorentina (1319237153), 11 trúng đích + 11 ra ngoài + 5 bị chặn = 27,
  còn 15 trong + 13 ngoài vòng cấm = 28. Loại phương án tự cộng.
  Kiểm tra [thống kê trận](https://highlightly.net/football-api/documentation/statistics/)
  và tìm trận có tổng đã xác nhận. Nếu thiếu, giữ null và báo chưa đạt SC-004.
  Công thức mới cần đặc tả và ví dụ kiểm chứng trước khi dùng.
- FR-010/012. [Danh sách cầu thủ](https://highlightly.net/football-api/documentation/players/)
  tìm theo tên và phân trang toàn cục. [Đội hình trận](https://highlightly.net/football-api/documentation/lineups/)
  chỉ xác nhận từng trận. Đối chiếu ID theo danh sách đăng ký đội từng mùa có nguồn
  xác nhận. Nếu chưa chứng minh đủ đội hình, báo thiếu. [Thống kê](https://highlightly.net/football-api/documentation/players/statistics/)
  của 177254 ở Manchester City có 35 trận, 27 bàn mùa 25/26 và 16 trận,
  15 bàn mùa 26/27. Một cầu thủ chưa chứng minh SC-006 cho cả 10 cặp.
- ID nguồn khác nhau. [Giữ ID nội bộ](data-model.md) vì xóa và nhập lại
  làm mất liên kết yêu thích. Chỉ thay URL cũng không xử lý được JSON mới.

### Điều kiện quyết định tại T144

Đối chiếu từng giải và mùa theo [quy tắc chứng cứ](contracts/highlightly.md).
Lưu mã trận, đường dẫn trường trả tổng, đơn vị, hai đội và mốc lấy. Nếu
không tìm được tổng trực tiếp, ghi thiếu riêng tổng sút ngay cả khi hai cách cộng
khớp nhau. Với FR-010, ưu tiên danh sách đăng ký và các đợt cập nhật do ban
tổ chức từng giải công bố. Danh sách CLB hiện tại và đội hình ra sân không
bao quát người đã rời đội hoặc chưa ra sân. Không giả định tài liệu công khai
tồn tại cho tất cả các mùa. Nếu thiếu nguồn hoặc không thể đối chiếu ID,
ghi rõ đội, mùa và lý do. Khi không có tệp đăng ký, dùng đội hình trận đã đối chiếu ID và ghi rõ phạm vi mẫu.

### Lịch, hạn mức và độ tin cậy

**Quyết định.** Chạy theo đợt trên [BASIC 100 lượt/ngày](https://highlightly.net/football-api/).
Với 100 trận/trang, hai mùa cần 39 lượt lịch (20 + 19), 10 bảng, 5 danh mục
và ít nhất 10 chi tiết. Tổng cơ sở 64, chưa tính đội hình, thử lại, tìm kiếm
và hai lượt hồ sơ/thống kê mỗi ID chưa lưu. 1.000 ID cần ít nhất 20 ngày
nếu dành toàn bộ quota cho hồ sơ. Chia theo phạm vi, lưu tiến độ giữa các đợt.

**Lý do.** Một trang lịch và một bảng mỗi giải mỗi giờ đã tốn 240 lượt/ngày.
Chọn đồng bộ mùa hiện tại hằng ngày (19 trang lịch và 5 bảng theo mẫu),
danh mục và mùa trước hằng tuần (thêm 30 lượt). Giữ 5 lượt dự phòng.
Phần còn lại dành cho chi tiết trận mới kết thúc, thử lại dữ liệu thiếu
sau ít nhất 6 giờ và luân phiên cầu thủ mỗi ngày. Ưu tiên việc dở dang.
Hết lượt thì hoãn và giữ mốc xác nhận cũ. Không dùng quota để phát trực tiếp.

## 4. Mô phỏng có thể chạy lại

**Quyết định.** Mỗi lần bắt đầu hoặc chạy lại tạo mã lần chạy mới tại trình duyệt.
Spring Boot đọc kịch bản cố định có phiên bản và trả trạng thái đầy đủ theo số giây
đã trôi qua. Trình duyệt yêu cầu ngay khi bắt đầu, mỗi 10 giây và ngay sau phục hồi.
Cả danh sách và chi tiết cùng đọc một bản trạng thái trong layout mô phỏng.

**Lý do.** Dữ liệu mẫu hữu hạn và chỉ đọc. Có thể tái hiện cùng một kịch bản,
đảo thứ tự phản hồi, ngắt kết nối và đính chính mà không ghi vào các bảng thật.
Ngưỡng 30 giây tính từ khi nhận thay đổi, cảnh báo sau hơn 120 giây chưa xác nhận.

**Phương án đã xét.** WebSocket hoặc SSE phù hợp khi nguồn phát sự kiện trực tiếp
liên tục. Ở bản này, truy vấn định kỳ cho phép khôi phục từ trạng thái đầy đủ
mà không cần lưu hàng đợi riêng cho từng người xem. Quy tắc chi tiết ở
[hợp đồng API](contracts/api.md).
