# Hợp đồng giao diện

| Điểm vào | Hành vi và kiểm tra |
|---|---|
| Shell và /settings | Mọi người mở được Cài đặt. Hai lựa chọn Sáng và Tối có nhãn và trạng thái chọn. Đổi ngay tại chỗ, không làm mất bộ lọc, vị trí, tiêu điểm hoặc dữ liệu nhập |
| Cài đặt đẩy | Phân biệt tắt, đang lưu, bật, bị chặn và không hỗ trợ. Từ chối quyền có hướng dẫn mở lại, không hỏi lặp. Khách xác nhận giờ Việt Nam HH:mm, gợi ý 07:00 nếu chưa có giờ đã lưu. Thành viên thấy 10 công tắc kể cả khi tắt đẩy. Giải thích chúng cũng chi phối hộp tin |
| Danh sách và tìm kiếm | Lọc trước, chia ổn định nhóm ưu tiên và nhóm còn lại rồi nhóm theo giải/mùa trong mỗi phần. Khóa và điểm neo gồm phần và giải/mùa. Dùng dấu kèm mọi nhãn áp dụng theo FR-003, phân biệt với trang trí hiện có. Không thay đổi thứ hạng hoặc vị trí đội nhà/khách |
| /favorites và chi tiết giải | Thêm lưu/bỏ giải như đội. Không cho lưu trận mô phỏng. Nút lưu trận biểu thị lựa chọn trực tiếp kể cả khi trận đã được ưu tiên qua đội/giải |
| Chuông và /notifications | Chỉ hiện khi đã xác thực, ẩn số 0. Có nhãn đọc được và nút Đánh dấu tất cả đã đọc. Hỗ trợ đang tải, trống kèm hướng dẫn, lỗi có thử lại, dữ liệu trễ kèm giờ cuối, tải thêm. Mở trang không làm đổi trạng thái đọc. Giữ nguyên operationId khi thử lại thao tác đọc tất cả |
| Mở tin | Đánh dấu đúng tin, mở trận theo ID, quay lại bằng điểm neo tin và độ lệch trong đúng viewId. Nếu tin hết hạn, chọn tin kế tiếp hoặc đầu trang. Xóa nội dung riêng khi đăng xuất, kể cả quay lại bằng lịch sử trình duyệt |
| Mở thông báo hệ thống | Tin riêng dẫn qua trang Thông báo để kiểm tra quyền và mở đúng trận. Bản tin khách hiển thị số trận kết thúc và liên kết lịch kết quả theo khoảng ngày tổng hợp. Chỉ cho phép đường dẫn nội bộ đã định nghĩa |

Đăng ký /sw.js từ cùng nguồn. Thử thách đăng ký mới dùng thông báo xác nhận bật, mã một lần có hạn 60 giây và POST /api/v1/push/device/confirm với challenge, cookie thiết bị, Origin và CSRF. PUT đăng ký mới trả 202 trong lúc chờ, chỉ báo bật khi GET xác nhận. Hết hạn giữ trạng thái cũ. Worker không lưu nội dung riêng. Dùng tag theo lượt gửi và lưu dấu đã xử lý đến hạn để chống trùng.

Kiểm tra bàn phím, nhãn hỗ trợ đọc màn hình, độ tương phản, các cỡ 320px và desktop. Tên dài và dấu tiếng Việt không bị cắt. Dùng nhãn chữ cho mọi trạng thái quan trọng, kể cả khi thiếu dữ liệu hoặc đang mô phỏng.
