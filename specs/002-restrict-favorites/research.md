# Phase 0 — Quyết định thiết kế

Các thời hạn, hạn mức và nhà cung cấp dưới đây là đề xuất triển khai có thể cấu hình,
không thay đổi các lựa chọn đã chốt trong [đặc tả](spec.md).

## Quyền truy cập, JWT và phiên

**Chọn** Spring Security trên MVC, xác thực email bằng AuthenticationManager và
PasswordEncoder. Dùng NimbusJwtEncoder và JwtDecoder của [Spring Security JWT](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html).
Chỉ chấp nhận RS256 với khóa tin cậy của môi trường, kiểm tra chữ ký, issuer,
audience theo mode, sub, sid, iat, nbf và exp. JWT không chứa email, mật khẩu hay danh sách.
JWT và phiên có cùng hạn tuyệt đối 30 phút. Sau đó yêu cầu đăng nhập lại.

**Lý do** JWT tự chứa vẫn có thể còn hạn sau khi đổi mật khẩu. Kiểm tra phiên đang
hoạt động trong PostgreSQL cho mỗi yêu cầu riêng giúp thu hồi ngay. Chưa cần refresh
token hoặc Redis. Đổi khóa có kế hoạch qua kid trong danh sách khóa cục bộ,
giữ khóa kiểm tra cũ tối đa đến khi phiên hợp lệ cuối hết hạn. Khi lộ khóa, loại
khóa ngay, thu hồi phiên liên quan. Không tải khóa từ địa chỉ do token chỉ định.

**Phương án đã cân nhắc** JWT trong localStorage đơn giản cho SPA nhưng mã trang đọc
được token. Chọn cookie HttpOnly, SameSite=Lax, host-only, Secure ở HTTPS.
Tách chuỗi lọc công khai để cookie hết hạn không làm hỏng lịch hoặc health.
Không nhận JWT từ query hay body. Kiểm tra Origin cố định và [CSRF của Spring](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)
cho mọi thao tác thay đổi, kể cả đăng nhập. Không bật CORS tùy ý. Đặt chính sách
chống nhúng trang, giới hạn nguồn script và không đưa dữ liệu riêng vào cache chung.

## Mật khẩu và thư

**Chọn** Argon2id với salt riêng do thư viện quản lý, khởi điểm 19 MiB, 2 lượt,
1 luồng theo [OWASP Password Storage](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html).
Đo lại tải và giới hạn số tác vụ băm đồng thời. Không lưu mật khẩu có thể giải mã.
Dùng mật khẩu 15–128 ký tự, cho dán, giữ nguyên khoảng trắng, không cắt ngầm.

**Lý do** Xác minh và khôi phục có mục đích khác nhau. Dùng mã ngẫu nhiên 32 byte
riêng từng lần, chỉ lưu SHA-256 của mã, hạn xác minh 24 giờ, đặt lại 15 phút.
Tách khỏi JWT để dùng đúng một lần. Theo [OWASP Forgot Password](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html),
trả lời chung, giảm chênh lệch thời gian bằng hàng đợi và băm giả khi đăng nhập
email không tồn tại. Giới hạn đề xuất 5 lần đăng nhập sai/15 phút/email và
30/IP, gửi 3 thư/giờ/email và 20/IP, cách nhau 60 giây. Giới hạn theo email
cho gửi thư vẫn trả 202, vượt ngưỡng IP trả 429. Dùng IP qua proxy tin cậy duy nhất.

**Phương án đã cân nhắc** Gửi đồng bộ dễ ràng buộc thời gian phản hồi vào SMTP.
Chọn hàng đợi trong PostgreSQL, tác vụ nền Spring Mail với timeout kết nối, đọc,
ghi và thử lại giới hạn. Không thêm message broker. Tránh ghi email, token, cookie,
mật khẩu, nội dung thư hoặc URL nhạy cảm vào log, theo dõi số lỗi và tuổi hàng đợi.

## Docker và thư theo môi trường

**Chọn** [Mailpit](https://mailpit.axllent.org/docs/install/docker/) cho development,
SMTP nội bộ mailpit:1025, giao diện 127.0.0.1:8025. Dùng tài khoản thử, không
chuyển tiếp thư. Production dùng [Amazon SES SMTP](https://docs.aws.amazon.com/ses/latest/dg/send-email-smtp.html)
với đầu cuối theo vùng, cổng 587, STARTTLS bắt buộc, kiểm tra chứng thư, tài khoản
SMTP riêng. Xác minh miền gửi, cấu hình DKIM, SPF và DMARC, xin quyền gửi ngoài
sandbox trước khi mở cho công chúng. Thử thư với địa chỉ kiểm soát được trên staging.

**Lý do** Cùng giao diện SMTP cho hai môi trường, có thể đổi nhà cung cấp qua cấu hình.
Tự vận hành máy chủ thư làm tăng phần quản trị. SES là dịch vụ ngoài Compose,
toàn bộ luồng phát triển chạy tại chỗ. Chế độ dữ liệu độc lập với cấu hình thư.

**Phương án vận hành** Compose cơ sở mặc định phát triển. Dùng service khởi tạo một lần
tạo cặp khóa thử trong volume riêng theo mode nếu chưa có. Backend UID 10001 chỉ đọc.
Production vô hiệu hóa bộ sinh khóa và Mailpit bằng profile không kích hoạt, bỏ mount
khóa thử, gắn khóa thật và thông tin SMTP qua secrets chỉ cho backend.
Giữ configtree của Real và API_FOOTBALL_KEY đúng dịch vụ. Thiếu khóa hoặc cấu hình
production phải dừng an toàn, không quay về cấu hình thử. Tách vai trò Flyway và
tài khoản chạy ứng dụng với quyền tối thiểu theo schema. Không dùng tài khoản
khởi tạo PostgreSQL làm tài khoản web production.

## Kiểm chứng bảo mật và quyền sở hữu

Giữ các GET công khai 001 bằng danh sách đường dẫn và phương thức cho phép ngay
khi thêm Security. Từ chối phần còn lại cho đến khi mở từng tuyến đã có kiểm thử.
Giữ coverage không web. Các IT bảo mật dùng ngữ cảnh web thật, MockMvc tích hợp
[springSecurity()](https://docs.spring.io/spring-security/reference/servlet/test/mockmvc/setup.html)
hoặc máy chủ cổng ngẫu nhiên. Kiểm tra yêu cầu có và thiếu cookie, CSRF, Origin
và quyền chủ. standaloneSetup chỉ dùng cho logic controller độc lập.

Chọn email trước và đặt mật khẩu khi xác minh để tránh kích hoạt mật khẩu do
người khác đặt. Chọn hạn chờ 48 giờ để còn thời gian gửi lại sau hạn mã 24 giờ.
Không nối dài hạn đăng ký qua gửi lại. Thứ tự xác nhận gửi theo generation
và attempt_no trong [mô hình](data-model.md), không dựa trên thứ tự thư đến.
Thu hồi JWT có hiệu lực ngay ở backend. Trên giao diện, kiểm tra mỗi 20 giây
và giới hạn tuổi xác nhận 30 giây để tính cả độ trễ hoặc mất phản hồi.

## Đồng bộ

**Chọn** Ghi từng mục và đọc lại theo sự kiện đã chốt. Không thay cả danh sách,
không tự đồng bộ nền qua WebSocket. Hai thiết bị có thể thay đổi các mục khác nhau
mà không ghi đè lẫn nhau. Thứ tự xác nhận lấy theo giao dịch đã commit, không dựa
vào đồng hồ máy khách. Dùng truy vấn lịch hiện có để giữ đúng ngày và dữ liệu thiếu.
