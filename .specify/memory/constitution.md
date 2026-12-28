<!--
Báo cáo tác động
- Phiên bản từ mẫu trống lên 1.0.0, lần ban hành đầu tiên.
- Năm nguyên tắc mới về định danh, cập nhật, phân tích, điều hướng và kiểm thử.
- Bổ sung phạm vi sản phẩm, quy trình phát triển và quy tắc sửa đổi.
- Không bỏ mục nào. Không còn trường cần bổ sung.
-->

# Football Livescore Predictions Constitution

## Core Principles

### I. Mỗi dữ liệu bóng đá phải gắn với đúng đối tượng

Mọi lịch đấu, kết quả và thống kê phải xác định được trận, hai đội, giải và mùa giải
tương ứng. Khi có nhiều vòng hoặc bảng đấu, phải giữ đúng ngữ cảnh đó. Tên hiển thị
có thể trùng nhau nên việc ghép dữ liệu phải dựa trên định danh ổn định. Khi đối chiếu
một kết quả, nhóm phát triển phải truy được nguồn và thời điểm ghi nhận.

### II. Tỷ số trực tiếp phải phản ánh trạng thái mới nhất đã xác nhận

Các màn hình đang hiển thị cùng một trận phải thống nhất về tỷ số và trạng thái
trong thời hạn cập nhật quy định ở đặc tả. Bản tin trùng hoặc cũ phải được bỏ qua.
Phải chấp nhận đính chính mới hơn, kể cả khi số bàn thắng giảm sau khi xem lại tình huống.
Mỗi tính năng trực tiếp phải xác định ngưỡng trễ, hiển thị lần cập nhật thành công
gần nhất và cho người xem biết khi dữ liệu mất kết nối hoặc quá hạn.

### III. Số liệu và nhận định phải kiểm chứng được

Mỗi phép so sánh phải ghi rõ đối tượng, đơn vị, khoảng thời gian hoặc số trận được tính.
Chỉ so sánh trực tiếp các chỉ số có cùng cách tính. Dữ liệu thiếu phải có nhãn riêng
để người xem phân biệt với giá trị 0. Mọi chỉ số tự tính phải có quy tắc và ví dụ
đối chiếu trong đặc tả. Nếu bổ sung dự đoán, phải ghi rõ đó là dự đoán, kèm thời điểm
lập và tách biệt với kết quả đã xác nhận.

### IV. Người xem phải giữ được ngữ cảnh khi tra cứu

Ngày, giờ và múi giờ phải nhất quán giữa lịch và chi tiết trận. Khi quay lại từ
một trang chi tiết, người xem phải thấy ngày, bộ lọc và vị trí vừa xem. Mọi trạng thái
quan trọng như đang đá, hoãn, kết thúc và dữ liệu trễ phải đọc được bằng chữ.
Màu sắc có thể bổ trợ cho nhãn trạng thái.

### V. Tiêu chí nghiệm thu phải bao gồm tình huống bất thường

Mỗi luồng chính phải có kịch bản kiểm thử độc lập với dữ liệu đầu vào và kết quả
mong đợi. Thay đổi liên quan đến cập nhật trực tiếp phải được kiểm tra với bản tin
trùng, sai thứ tự, đính chính và mất kết nối. Thay đổi liên quan đến thống kê
phải có ví dụ tính tay, bao gồm trường hợp thiếu dữ liệu. Các kiểm thử này phải
có thể chạy lại với cùng đầu vào để tái hiện lỗi.

## Phạm vi sản phẩm và dữ liệu

Ứng dụng phục vụ người theo dõi bóng đá từ lúc tra lịch, xem diễn biến trực tiếp
đến khi phân tích kết quả trong bối cảnh của giải, đội và cầu thủ. Phạm vi từng
phiên bản do đặc tả tính năng xác định.

- Tài liệu nghiệp vụ và nội dung hướng tới người dùng dùng tiếng Việt. Giữ nguyên
  tên riêng, mã yêu cầu và các tiêu đề cấu trúc cần cho Spec Kit.
- Mỗi kế hoạch phải nêu nguồn dữ liệu dự kiến, giải và mùa được hỗ trợ, độ phủ
  thống kê, tần suất cập nhật và cách xử lý khi thiếu dữ liệu.
- Dữ liệu mô phỏng dùng trong bản trình diễn phải được ghi nhãn để người xem
  biết trận đấu nào đang được mô phỏng.

## Quy trình phát triển và nghiệm thu

1. Viết đặc tả theo hành trình người dùng, ghi thứ tự ưu tiên, giả định và tiêu chí đo.
2. Khi lập kế hoạch, đối chiếu từng nguyên tắc với các quyết định liên quan.
   Ghi rõ cách kiểm tra và lý do nếu nguyên tắc nằm ngoài phạm vi thay đổi.
3. Gắn công việc triển khai và kiểm thử với câu chuyện người dùng hoặc mã yêu cầu.
4. Trước khi hoàn thành, đối chiếu kết quả kiểm thử với tiêu chí nghiệm thu,
   ghi rõ các giới hạn dữ liệu và cập nhật tài liệu khi hành vi thay đổi.

## Governance

Khi đặc tả hoặc kế hoạch mâu thuẫn với nguyên tắc đã ban hành, nhóm phải xử lý
mâu thuẫn trước khi triển khai phần liên quan. Người rà soát phải kiểm tra sự
phù hợp ở bước lập kế hoạch và khi duyệt thay đổi.

Đề xuất sửa đổi phải nêu lý do, các yêu cầu bị ảnh hưởng và cách chuyển đổi
nếu cần. Khi người phụ trách dự án thông qua, cập nhật tài liệu liên quan,
phiên bản và ngày sửa đổi. Tăng phiên bản chính khi bỏ hoặc thay đổi nguyên tắc
gây mất tương thích, phiên bản phụ khi thêm hoặc mở rộng nguyên tắc, và phiên bản
vá khi chỉ làm rõ câu chữ.

**Version**: 1.0.0 | **Ratified**: 2026-12-25 | **Last Amended**: 2026-12-25
