# Nghiên cứu kỹ thuật cho bản theo dõi bóng đá

Ngày 2026-12-27 · [Đặc tả](spec.md) · [Kế hoạch](plan.md)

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

**Quyết định.** Chọn API-Football v3 làm nguồn dự kiến. Spring Boot giữ
`API_FOOTBALL_KEY`, gửi qua `x-apisports-key` tới `https://v3.football.api-sports.io`.
Mã nguồn ngoài chỉ được sử dụng khi nhập dữ liệu. Đọc qua PostgreSQL để người
xem có thể tra cứu cùng một trận mà không tiêu tốn thêm lượt gọi.

**Lý do.** Nhà cung cấp mô tả cả lịch, bảng, sự kiện, thống kê và cầu thủ theo
giải và năm bắt đầu mùa. Cờ `coverage` là chỉ báo khả năng thu thập, dữ liệu từng
trận phải được thử riêng. [Hướng dẫn API-Football](https://www.api-football.com/news/post/how-to-get-started-with-api-football-the-complete-beginners-guide)
· [Độ phủ](https://www.api-football.com/coverage)

**Phương án đã xét.** Gọi nhà cung cấp trực tiếp từ trình duyệt làm lộ thông tin
truy cập và nhân số lượt gọi theo người xem. Một nguồn thứ hai sẽ cần đối chiếu
định danh đội, cầu thủ và mùa. Chỉ đánh giá nguồn bổ sung nếu kiểm tra sau đây thiếu dữ liệu.

### Quyền truy cập cho hai mùa

Tại ngày lập kế hoạch, hai mùa dự kiến là 2026/27 và 2025/26. Xác nhận lại năm
bắt đầu của từng giải khi chạy. Trong năm 2026, gói Free của API-Football chỉ
cho phép các mùa bắt đầu từ 2022 đến 2024 và ba trang đầu của `/players`.
Vì vậy, cần tài khoản có quyền đọc hai mùa mục tiêu và đủ trang cầu thủ để
nhập toàn giải. Nếu thiếu quyền, vẫn có thể chạy kiểm thử với hồ sơ `demo`.
Ghi rõ phần thiếu trong báo cáo thật và giữ nguyên phạm vi đã chốt ở FR-001.
[Giới hạn mùa và phân trang](https://www.api-football.com/news/post/how-to-get-all-data-from-a-league-with-api-football)

### Kiểm tra trước khi nhập hàng loạt

1. Dùng `/status` và `/leagues` để xác định hạn mức, quyền truy cập mùa, ID giải,
   nước và năm bắt đầu mùa. Đọc cờ độ phủ theo mùa và thử các truy vấn bên dưới
   để xác nhận quyền thực tế. Ghép Premier League với Anh, La Liga với Tây Ban Nha,
   Serie A với Ý, Bundesliga với Đức và Ligue 1 với Pháp. Chọn mùa hiện tại theo
   nguồn và mùa liền trước theo thứ tự năm. Nếu nguồn chưa xác nhận mùa mới,
   giữ bộ đã công bố và báo thiếu dữ liệu của mùa mới.
2. Cho mỗi cặp giải và mùa, đọc `/fixtures` và `/standings` với `league`,
   `season`. Đối chiếu ít nhất một kết quả đã kết thúc và bảng có thứ hạng,
   điểm, thống kê đội. Ghi lại mốc cập nhật. Đổi bảng được kiểm bằng mẫu riêng.
3. Với **cùng một trận** đã kết thúc, đọc `/fixtures/events` và
   `/fixtures/statistics` theo `fixture`. Phải có sự kiện cùng bốn số đã xác nhận
   gồm `Total Shots` và `Shots on Goal` cho cả hai đội. Chấp nhận 0. Nếu thiếu,
   thử trận khác trong cùng cặp. Kiểm tra cả lỗi trong nội dung khi HTTP trả 200.
4. Duyệt `/players?league=…&season=…&page=…` tới `paging.total` khi nhập đầy đủ.
   Trong lần kiểm tra độ phủ, thử đọc trang đầu và trang cuối theo nhà cung cấp.
   Ghi riêng quyền đọc đủ trang và kết quả đối chiếu hồ sơ tối thiểu. Nếu bị chặn
   giữa chừng, giữ nguyên đội hình đã công bố, đánh dấu lần nhập chưa hoàn tất.
   Chọn đúng dòng thống kê theo giải, mùa và đội. Kiểm tra ít nhất một cầu thủ
   có `games.appearences` và `goals.total` xác định, đối chiếu tên trường với
   phản hồi thực. Không cộng dồn số liệu của hai đội.
   [Ví dụ lấy dữ liệu theo giải](https://www.api-football.com/news/post/how-to-get-all-data-from-a-league-with-api-football)
   · [Các trường thống kê](https://www.api-football.com/documentation-v3)
5. Lưu báo cáo kiểm tra có 10 dòng, mỗi dòng chứa giải, mùa, thời điểm, mã trận,
   kết quả, số sự kiện, bốn số về cú sút, mốc bảng, đội, mã cầu thủ, số lần ra sân,
   bàn thắng và lý do thiếu. Chỉ đạt khi đủ **10/10**. Mẫu kiểm thử không thay
   cho dữ liệu thật trong báo cáo này.

### Lịch, hạn mức và độ tin cậy

- Nhập lịch hai mùa, bảng và cầu thủ theo trang. Ưu tiên các trận kiểm chứng,
  sau đó bổ sung trận đã kết thúc theo hạn mức. Mỗi giờ cập nhật lịch và bảng
  của năm giải mùa hiện tại. Cập nhật cầu thủ và danh mục mỗi ngày. Với trận
  mới kết thúc, lấy diễn biến và thống kê, thử lại phần còn thiếu sau 6 giờ
  và khi đối soát hằng ngày. Kiểm tra lại mùa trước mỗi tuần.
- Riêng lịch và bảng đã cần khoảng 5 × 2 × 24 = 240 lượt/ngày nếu mỗi truy vấn
  dùng một lượt. Mức miễn phí công bố 100 lượt/ngày và giới hạn mùa. Dự toán
  bằng số trang, số trận và lượt thử lại thực tế. Khi đủ quyền nhưng ít lượt, chuyển sang
  nhập theo đợt có kiểm soát, hiển thị mốc dữ liệu và ghi nhận khoảng trống.
  Chưa xác minh quyền tài khoản hay độ phủ thực tế. [Hạn mức API-Football](https://www.api-football.com/pricing)
- Kiểm tra ngân sách trước khi gọi. Khi bị giới hạn, tôn trọng thời gian chờ
  của nguồn hoặc dừng tới kỳ tiếp theo. Thử lại lỗi tạm thời tối đa ba lần với
  khoảng chờ tăng dần. Lỗi quyền truy cập dừng lần nhập và báo nguyên nhân.
  Giữ bản công bố gần nhất. Nhật ký chỉ ghi mã lần chạy, phạm vi, số trang,
  số dòng, thời điểm, hạn mức còn lại và loại lỗi.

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
