# Phase 0 — Quyết định kỹ thuật cho 003

## 1. Độ phủ nguồn và thời gian

**Chọn** so sánh các phiên bản đã được ImportPublisher.publishChecked chấp nhận. Ghi nhận sau khi kiểm tra thứ tự và trước khi giao dịch kết thúc. Lấy lịch từ FixtureImporter và HighlightlySchedule, diễn biến từ MatchDetailImporter. Chỉ xử lý nguồn đang phục vụ ScheduleSource. Lần nhập đầu, chuyển nguồn, nhập lại kho lịch sử và khởi động lại trên dữ liệu có sẵn chỉ lập mốc so sánh nếu thiếu mốc. Không phát lại sự kiện cũ.

**Lý do** SyncScheduler.Real kiểm tra mỗi 60 giây nhưng lịch mùa hiện tại theo chu kỳ ngày và chi tiết còn thiếu của trận đã kết thúc theo chu kỳ 6 giờ. Đọc trang thường xuyên hơn không bổ sung dữ liệu. Bổ sung lượt đồng bộ cho các trận sắp đá và đang đá trên tiến trình nhập Real được phép ghi. Mục tiêu kiểm tra mỗi 60 giây từ 30 phút trước giờ đấu đến xác nhận kết thúc, ưu tiên trận đang đá, gộp yêu cầu theo khả năng nguồn, giữ dự phòng 5 lượt gọi như README. Kiểm tra lại kết quả sau trận qua lịch đối soát. Khi thiếu hạn mức, giữ mốc xác nhận thật và báo trễ. Không bật nhập trên vai trò web production.

**Phương án đã xét** lấy sự kiện lúc người xem mở trang sẽ mất cập nhật khi đóng ứng dụng. Không dùng thời điểm truy vấn trang để tính độ mới. Tách độ trễ nhà cung cấp khỏi độ trễ sau khi nhận dữ liệu.

## 2. Mười loại sự kiện

**Chọn** lấy trạng thái và tỷ số từ lịch, thẻ đỏ và quyết định phạt đền từ chi tiết đã xác nhận. V5 và MatchDetailImporter hiện phân biệt RED_CARD, GOAL, MISSED_PENALTY. Giá trị penalty đang chuyển thành GOAL. Chỉ bổ sung PENALTY_AWARDED khi mẫu nguồn chứng minh quyết định riêng, có kiểm thử hủy quyết định và phân biệt loạt luân lưu. Ghi nhận khả năng này riêng cho từng nguồn. Nếu nguồn thiếu, thông báo giới hạn trong Cài đặt và không công bố đã hỗ trợ đủ 10 loại trên Real.

**Lý do và phương án đã xét** cú đá thành công hoặc thất bại không chứng minh thời điểm trọng tài cho hưởng phạt đền. Bảng match_event được dựng lại, nên không so sánh bằng vị trí dòng. Ưu tiên mã sự kiện nguồn, nếu thiếu dùng trận, loại, hiệp, phút, phút bù, đội, cầu thủ và số lần xuất hiện trong cùng nhóm. Trường hợp không thể đối chiếu thì chờ xác nhận thay vì báo trùng. Thu hồi hoặc giảm tỷ số là một đính chính, không phát thêm tin tỷ số cho cùng lần sửa.

## 3. Quyền riêng tư và độ tin cậy

**Chọn** lưu sự kiện, tập người nhận và hàng đợi gửi trong PostgreSQL cùng giao dịch. Hợp các tài khoản theo trận, hai đội và giải, lọc tùy chọn trước khi ghi. Khóa duy nhất chống nhân bản khi nhiều điều kiện cùng khớp. Tiến trình gửi lấy lô nhỏ sau commit, kiểm tra lại phiên và trạng thái thiết bị. Không gọi dịch vụ mạng trong giao dịch nhập.

**Lý do và phương án đã xét** gửi trực tiếp dễ báo cả thay đổi đã rollback. Chưa cần thêm dịch vụ hàng đợi. Dùng polling 10 giây khi màn hình hoạt động và làm mới khi mở lại. Dùng chung chu kỳ cho chuông, lịch và chi tiết đang xem. Không phụ thuộc kết nối thường trực của tab để gửi đẩy.

## 4. Đẩy khi đóng trang

**Chọn** [Push API](https://developer.mozilla.org/en-US/docs/Web/API/Push_API) với service worker cùng nguồn, HTTPS khi triển khai, thư viện Java Web Push hỗ trợ [VAPID](https://www.rfc-editor.org/rfc/rfc8292.html) và [thời hạn chuyển tin](https://www.rfc-editor.org/rfc/rfc8030.html). Khóa riêng nằm trong bí mật của tiến trình gửi, tách theo môi trường. Chỉ xin quyền sau thao tác bật. Tin cá nhân chỉ mang mã chuyển phát ngẫu nhiên, worker lấy nội dung sau kiểm tra lại phiên. Xóa thông báo cá nhân đã hiển thị khi đổi phiên trên trình duyệt. Không ghi endpoint, khóa, cookie hay nội dung riêng vào log.

**Lý do và phương án đã xét** thông báo do tab tạo không đáp ứng yêu cầu đóng trang. Dịch vụ đẩy chấp nhận tin chưa chứng minh người dùng đã nhận. Đo riêng thời điểm hiển thị trên thiết bị thử nghiệm. Chặn đích gửi ngoài các dịch vụ push HTTPS đã duyệt, không chuyển hướng, giới hạn số đăng ký và số lần gửi lại.

## 5. Quy ước cho lịch gửi

**Chọn** dùng Asia/Ho_Chi_Minh và quy tắc FR-009 trong [đặc tả](spec.md). Sau khi kết thúc phiên đặt lại mốc, giữ giờ khách và giới hạn theo ngày.

**Lý do và phương án đã xét** cắt theo ngày lịch dễ bỏ sót trận kết thúc sau giờ gửi. Nhắc trận dùng giờ đấu đã xác nhận và đồng hồ máy chủ, không dùng bộ đếm trên tab.

## 6. Hiển thị và phông chữ

**Chọn** lưu lựa chọn sáng/tối tại trình duyệt, áp dụng trước khi vẽ trang, mặc định sáng kể cả khi hệ điều hành tối. Đóng gói nội bộ [Be Vietnam Pro](https://raw.githubusercontent.com/google/fonts/main/ofl/bevietnampro/METADATA.pb) và [Noto Sans](https://raw.githubusercontent.com/google/fonts/main/ofl/notosans/METADATA.pb) cùng giấy phép, đủ Latin, tiếng Việt, dấu tổ hợp, chữ đứng và nghiêng ở 400/600/700/900. Kiểm tra phông thực tế trình duyệt dùng với chuỗi tiếng Việt tách riêng biểu tượng.

**Lý do và phương án đã xét** style.css hiện dùng Arial và nền tối. Dựa vào phông hệ thống hoặc tải qua CDN khiến hình thức phụ thuộc môi trường. Dùng màu theo vai trò cho nền, chữ, viền, trạng thái, focus và hover trên toàn bộ trang, giữ chữ số có chiều rộng cố định cho tỷ số.
