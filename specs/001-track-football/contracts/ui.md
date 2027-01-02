# Hợp đồng giao diện web

Giao diện tiếng Việt dùng [API v1](api.md). Mỗi trang có tiêu đề, trạng thái tải,
thông báo khi dữ liệu rỗng, hành động thử lại khi `retryable=true` và mốc xác nhận khi có dữ liệu.
Dùng nhãn chữ cho trạng thái, thời gian, đơn vị và dữ liệu mô phỏng. Cho phép dùng
bàn phím để lọc, mở kết quả và quay lại. Thông báo thay đổi tỷ số cho trình đọc
màn hình, giữ nguyên tiêu điểm khi dữ liệu cập nhật.

| Tuyến Next.js | Hành vi quan sát được | Đối chiếu |
|---|---|---|
| `/?date=…&leagueId=…` | Ngày mặc định theo thiết bị, hiển thị múi giờ, điều hướng ngày, nhóm theo giải và mùa. Mở bảng xếp hạng đúng mùa của nhóm. Ngày trống đã xác nhận có “Không có trận phù hợp”, xóa lọc và mở “Mô phỏng” | FR-001, FR-002 |
| `/matches/[matchId]` | Tỷ số, luân lưu riêng, diễn biến theo phút gồm bù giờ, nhãn bàn bị hủy, thống kê hai cột dưới đúng đội, % kiểm soát bóng, phân biệt 0 và “Chưa có dữ liệu” | FR-005–007 |
| `/leagues/[leagueId]?seasonId=…&stageId=…` | Chọn mùa và bảng, cập nhật cả tiêu đề và dòng cùng lúc. Mở hồ sơ đội còn tham dự. Đội đã rời mùa có nhãn “Không còn tham dự” và không có liên kết. Ghi lý do nếu giai đoạn không xếp hạng | FR-008 |
| `/search?q=…&page=…` | Nhóm hoặc ghi nhãn loại kết quả. Phân biệt cầu thủ cùng tên qua đội, vị trí và mùa. Chọn kết quả để mở đúng trang | FR-009 |
| `/teams/[teamId]?seasonId=…` | Khi `squadPartial`, ghi “Đội hình chưa đầy đủ”. Đội hình dẫn tới cầu thủ, lịch và kết quả dẫn tới trận. Khi thiếu nguồn cầu thủ, báo chưa có đội hình và giữ lịch, kết quả, phong độ. Phong độ theo góc nhìn đội kèm số trận thực tế | FR-010–011 |
| `/players/[playerId]?seasonId=…&teamId=…` | Vị trí, đội, giải, mùa, ra sân, bàn và kiến tạo. Đổi đội phải đổi đồng thời phạm vi và số liệu | FR-012 |
| `/simulations` và `/simulations/[matchId]` | Chọn kịch bản, bắt đầu, xem tất cả hoặc đang diễn ra, mở trận và chạy lại. Luôn ghi “Mô phỏng” cạnh tỷ số. Có lối trở về lịch thật | FR-001–005 |

Nếu `meta.unconfirmedLeagueIds` có phần tử, hiện “Lịch chưa được xác nhận”
kèm tên các giải đó, nút thử lại, các trận đã biết và lối mở mô phỏng.
Ẩn thông báo ngày trống. Duy trì ngày, múi giờ, bộ lọc và vị trí khi thử lại.

## Điều hướng và lỗi

- Xác định ngày sau khi lấy múi giờ trình duyệt. Lưu ngày, bộ lọc, mùa và bảng
  trong URL tương ứng. Lưu mã phần tử và độ lệch cuộn theo mục lịch sử duyệt.
  Khi quay lại, đợi tải xong danh sách rồi phục hồi. Nếu trận đã rời bộ lọc,
  giữ bộ lọc và cuộn về đầu. Giữ múi giờ nhất quán khi chuyển sang chi tiết.
- Khi gặp `DATE_OUT_OF_RANGE`, hiện “Ngày nằm ngoài phạm vi dữ liệu” cùng các
  khoảng ngày trong `error.supportedRanges`. Cho đổi ngày, giữ bộ lọc giải và
  lối vào mô phỏng. Chỉ hiện “Không có trận phù hợp” khi lịch trả 200 và rỗng.
- Khi `Match.minute` là `null`, ẩn phút hiện tại và giữ nhãn trạng thái. Hiện
  phút 0 nếu kịch bản trả 0. Hiển thị phút và bù giờ của từng sự kiện độc lập.
- Khi đổi giải hoặc mùa, bỏ lựa chọn bảng cũ nếu không thuộc phạm vi mới.
  Bỏ phản hồi đến muộn của truy vấn trước. Mất kết nối sau khi đã tải thì giữ
  nội dung gần nhất, hiển thị cảnh báo và giờ xác nhận. Lỗi tạm thời có “Thử lại”.
- Giữ phiên chạy trong layout chung dưới `/simulations`. Bấm quay lại từ chi tiết
  giữ bộ lọc và thời gian đã chạy. Khi tải lại trang chi tiết mà thiếu phiên, đưa
  về chọn kịch bản. Không tra mã mẫu ở tuyến thật. Bộ lọc “Đang diễn ra” loại trận
  vừa kết thúc nhưng cho phép người đang mở chi tiết xem kết quả cuối.
- Khi chưa có trận hoàn tất, ghi “Chưa có trận hoàn tất”. Trận hoãn giữ nhãn
  “Hoãn” ở ngày cũ cho đến khi có lịch mới. Trận sắp đá ghi giờ hẹn. Mục yêu
  thích dành cho P3.
