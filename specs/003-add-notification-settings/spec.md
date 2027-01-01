# Feature Specification: Thông báo bóng đá, ưu tiên mục yêu thích và giao diện sáng/tối

**Feature Branch** — main (nhánh hiện tại, mã đặc tả 003-add-notification-settings)
**Created** — 2026-12-31
**Status** — Draft
**Input** — Ưu tiên và đánh dấu trận, đội, giải yêu thích. Người đã đăng nhập có mục Thông báo. Mọi người có thể bật/tắt thông báo đẩy và chọn giao diện sáng/tối trong Cài đặt.

## Clarifications

### Session 2026-12-31

- Q: Khi bật thông báo đẩy, mỗi nhóm nhận gì? → A: Khách nhận bản tin tổng hợp kết quả mỗi ngày. Người đã đăng nhập chỉ nhận diễn biến liên quan đến mục yêu thích.
- Q: Khách nhận bản tin tổng hợp hằng ngày vào lúc nào? → A: Khách tự chọn giờ nhận trong Cài đặt theo giờ Việt Nam.
- Q: Thông báo cá nhân được lưu bao lâu? → A: 30 ngày kể từ khi tạo.
- Q: Quản lý trạng thái đọc thế nào? → A: Mở từng tin để đánh dấu đã đọc, hiển thị số chưa đọc trên chuông và cho phép “Đánh dấu tất cả đã đọc”.
- Q: Người đã đăng nhập có thể chọn nhận những sự kiện nào? → A: Bật/tắt riêng từng loại trong Cài đặt, gồm nhắc trước trận 15 phút, bắt đầu, đổi tỷ số, thẻ đỏ, phạt đền, hoãn, hủy, đổi lịch, kết thúc và đính chính.
- Giao diện mặc định do người dùng xác nhận là Sáng (Light). Theo yêu cầu hỗ trợ tiếng Việt, chọn [Be Vietnam Pro](https://raw.githubusercontent.com/google/fonts/main/ofl/bevietnampro/METADATA.pb) và [Noto Sans](https://raw.githubusercontent.com/google/fonts/main/ofl/notosans/METADATA.pb).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Theo dõi mục yêu thích (Priority: P1)

Tôi muốn thấy ngay các mục mình quan tâm và biết trận nào vừa có thay đổi khi mở Thông báo.

**Why this priority** — Đây là cách người dùng tìm nhanh các trận liên quan giữa nhiều giải đang diễn ra.

**Independent Test** — Dùng tài khoản A, tài khoản B trống và một khách trên cùng thiết bị. Tắt thông báo đẩy. Cho đội X thi đấu trận M thuộc giải G và chuẩn bị một trận không liên quan.

**Acceptance Scenarios**

1. **Given** A lần lượt chỉ lưu M, chỉ lưu X hoặc chỉ lưu G, **When** mở danh sách tương ứng, **Then** mục đã lưu đứng đầu, có dấu yêu thích và M được ưu tiên trong lịch ở cả ba lần thử.
2. **Given** A lưu cả ba, **When** M đổi tỷ số và trận không liên quan kết thúc, **Then** A thấy đúng một tin về M trong Thông báo. Mở tin dẫn đến M và quay lại giữ vị trí đọc.
3. **Given** A bỏ lưu M và X, **When** M kết thúc, **Then** A vẫn nhận tin qua G. Sau khi bỏ cả G, M mất ưu tiên và các thay đổi tiếp theo không tạo tin cho A.
4. **Given** A đang xem tin, **When** đăng xuất hoặc hết phiên, **Then** mục Thông báo biến mất, mở lại đường dẫn yêu cầu đăng nhập và không hiện tin cũ. B đăng nhập thấy trạng thái chưa có tin và thứ tự mặc định.

5. **Given** A có hai tin chưa đọc, **When** A mở danh sách, **Then** chuông vẫn hiện 2. Mở một tin rồi quay lại làm số đếm giảm còn 1. Mở lại tin đó không làm giảm thêm.
6. **Given** A còn tin chưa đọc, **When** A chọn “Đánh dấu tất cả đã đọc”, **Then** mọi tin hiện có của A chuyển sang đã đọc, chuông ẩn số đếm và lịch sử vẫn còn. Tin đến sau đó làm số đếm tăng lên 1.

### User Story 2 - Kiểm soát thông báo đẩy (Priority: P2)

Tôi muốn tự quyết định có nhận tin trên thiết bị khi không mở ứng dụng hay không, kể cả khi chưa đăng nhập.

**Why this priority** — Người xem có thể theo dõi kết quả từ xa và chủ động tránh bị làm phiền.

**Independent Test** — Trên thiết bị hỗ trợ, thử cả khách và A yêu thích M. Dùng một trận công khai khác làm đối chứng.

**Acceptance Scenarios**

1. **Given** khách chưa bật nhận tin và có kết quả đủ điều kiện trong kỳ, **When** bật trong Cài đặt, cấp quyền, chọn 08:15 rồi mở lại Cài đặt và rời ứng dụng, **Then** giờ đã lưu vẫn là 08:15 và thiết bị nhận một bản tin tổng hợp kết quả theo giờ đó, không nhận từng kết quả riêng lẻ. Khách vẫn không thấy mục Thông báo.
2. **Given** A đã bật nhận tin, **When** M đổi tỷ số rồi kết thúc, **Then** thiết bị nhận một tin cho mỗi thay đổi của M, không nhận tin trận đối chứng hay bản tin dành cho khách.
3. **Given** A tắt nhận tin, **When** có thay đổi mới, **Then** thiết bị không nhận tin đẩy và mục Thông báo vẫn cập nhật. Mở lại Cài đặt vẫn thấy trạng thái tắt.
4. **Given** quyền bị từ chối hoặc thu hồi, **When** mở Cài đặt, **Then** ứng dụng hiển thị trạng thái bị chặn và hướng dẫn cấp lại quyền. Nếu thiết bị không hỗ trợ, ứng dụng nêu rõ lý do và vẫn cho đổi giao diện.

5. **Given** A bật thông báo đẩy và chỉ tắt thẻ đỏ, **When** M có thẻ đỏ rồi đổi tỷ số, **Then** cả hai kênh chỉ có tin đổi tỷ số. Đăng nhập lại vẫn thấy thẻ đỏ tắt. Bật lại chỉ áp dụng cho thẻ đỏ mới.

### User Story 3 - Chọn giao diện (Priority: P3)

Tôi muốn chọn nền sáng hoặc tối để dễ đọc tỷ số trong các điều kiện ánh sáng khác nhau.

**Why this priority** — Lựa chọn này cải thiện trải nghiệm trên mọi màn hình và có thể sử dụng độc lập.

**Independent Test** — Thử đổi sáng sang tối rồi ngược lại với khách và tài khoản A khi đang xem lịch đã lọc.

**Acceptance Scenarios**

1. **Given** người xem đang ở một ngày và giải cụ thể, **When** đổi giao diện trong Cài đặt rồi quay lại, **Then** giao diện mới áp dụng ngay, giữ nguyên ngày, bộ lọc, vị trí và lựa chọn nhận tin.
2. **Given** người xem đã chọn giao diện tối, **When** mở lại ứng dụng và xem chi tiết trận, **Then** giao diện vẫn tối và các nhãn trạng thái, tỷ số, dấu yêu thích nếu có đều đọc được.

### Edge Cases

- Với M lần lượt nhận 1–0, bản lặp 1–0, bản cũ 0–0 và đính chính mới 0–0, chỉ tạo tin cho lần đầu và lần đính chính. Ghi rõ “Đính chính” và hiển thị 0–0 ở trạng thái hiện tại.
- Khi mất kết nối hoặc quá 120 giây chưa xác nhận lại, giữ tin đã có, hiện giờ xác nhận cuối và cảnh báo bằng chữ. Khi kết nối lại, cập nhật theo bản xác nhận mới nhất, không gửi dồn các tỷ số đã lỗi thời.
- Nếu hai giải trùng tên, lưu một giải không ưu tiên trận của giải kia. Bộ lọc không có kết quả vẫn trả danh sách trống.
- Với tin tạo lúc 08:00 ngày 01/01/2027 theo giờ Việt Nam, người nhận vẫn xem được lúc 07:59 ngày 31/01/2027. Từ 08:00 ngày 31/01/2027, tin biến mất kể cả khi danh sách đang mở. Nếu đây là tin cuối, hiển thị trạng thái chưa có tin.
- Trận dự kiến lúc 20:00 được đổi sang 21:00 trước 19:45 thì chỉ nhắc lúc 20:45. Hủy lịch nhắc khi hoãn, hủy hoặc mất mọi lý do theo dõi. Không nhắc bù nếu đã qua mốc 15 phút. Mỗi giờ đấu đã xác nhận có tối đa một lời nhắc cho mỗi tài khoản.
- Chỉ báo thẻ đỏ hoặc phạt đền khi nguồn xác nhận, không suy đoán từ tỷ số. Quyết định cho hưởng phạt đền và bàn thắng sau đó là hai sự kiện độc lập. Khi quyết định bị rút lại, áp dụng lựa chọn đính chính.
- Khi tin chưa đọc hết hạn, loại tin khỏi bộ đếm. Khi đổi tài khoản, xóa ngay số đếm của tài khoản cũ khỏi màn hình. Nếu không lưu được trạng thái đọc, giữ số đếm đã xác nhận và cho thử lại.
- Nếu lưu cài đặt thất bại, báo lỗi bằng chữ, hiển thị lựa chọn đã lưu gần nhất và cho thử lại. Không báo bật thành công khi chưa được cấp quyền.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001** Giữ quy tắc tài khoản của đặc tả 002 cho trận và đội. Cho phép người đã đăng nhập thêm, bỏ và xem lại giải yêu thích theo tài khoản sau khi đăng nhập lại.
- **FR-002** Sau khi áp dụng ngày và bộ lọc, đưa các mục yêu thích lên đầu danh sách trận, đội và giải tương ứng. Giữ thứ tự gốc trong từng nhóm, không lặp mục và không thay đổi thứ hạng thi đấu.
- **FR-003** Ưu tiên cả trận có đội hoặc giải yêu thích. Dùng dấu kèm nhãn phân biệt “Trận yêu thích”, “Đội yêu thích” và “Giải yêu thích” theo mọi lý do phù hợp. Cập nhật ngay khi lưu hoặc bỏ lưu thành công.
- **FR-004** Chỉ người đã đăng nhập thấy và truy cập được Thông báo của chính mình. Khi phiên kết thúc, ẩn tin, bỏ ưu tiên riêng và dừng gửi tin cá nhân đến thiết bị đó.
- **FR-005** Với mỗi trận khớp ít nhất một mục yêu thích tại thời điểm sự kiện, tạo một tin trong ứng dụng nếu loại sự kiện đang bật theo FR-014. Mười loại gồm nhắc trước giờ bóng lăn 15 phút, bắt đầu, đổi tỷ số, thẻ đỏ, quyết định cho hưởng phạt đền, hoãn, hủy, đổi lịch, kết thúc và đính chính. Không tạo lại tin cho sự kiện trước lúc lưu. Bỏ yêu thích không xóa tin đã tạo hoặc thay đổi thời điểm hết hạn.
- **FR-006** Lưu từng thông báo cá nhân trong 30 ngày (720 giờ) kể từ lúc tạo, sau đó tự động xóa. Xếp tin còn hạn mới nhất trước. Mỗi tin nêu hai đội, giải, mùa, vòng hoặc bảng nếu có, thay đổi và thời điểm theo múi giờ của lịch. Mở đúng trận và giữ ngữ cảnh khi quay lại. Khi chưa có tin, giải thích cách theo dõi trận, đội hoặc giải.
- **FR-007** Áp dụng quy tắc bản tin trùng, cũ, đính chính và mất kết nối ở Edge Cases cho cả hai kênh. Khi đang kết nối, đồng bộ mục Thông báo đang mở với lịch và chi tiết trong 30 giây kể từ khi ứng dụng nhận thay đổi đã xác nhận.
- **FR-008** Mọi người đều mở được Cài đặt. Mặc định tắt thông báo đẩy, chỉ xin quyền khi người xem chọn bật. Phản ánh quyền thực tế và xử lý trường hợp bị chặn hoặc không hỗ trợ như ở câu chuyện 2.
- **FR-009** Khi bật và có quyền, xét trạng thái đăng nhập tại thời điểm gửi. Khách tự chọn giờ và phút nhận bản tin tổng hợp kết quả hằng ngày trong Cài đặt theo giờ Việt Nam. Khi đổi giờ, chỉ dùng lịch mới cho các lần gửi tiếp theo, tối đa một bản tin mỗi ngày. Người đã đăng nhập chỉ nhận diễn biến theo FR-005 liên quan đến mục yêu thích của mình. Tài khoản chưa có mục yêu thích không nhận tin đẩy. Quy tắc này áp dụng kể cả khi ứng dụng không mở. Mỗi thiết bị nhận tối đa một tin đẩy cho cùng một sự kiện. Tắt có hiệu lực với mọi sự kiện tiếp theo, không ảnh hưởng FR-005.
- **FR-010** Mặc định Sáng (Light) khi chưa có lựa chọn đã lưu, kể cả khi hệ điều hành dùng giao diện tối. Cho phép mọi người chọn Sáng hoặc Tối. Áp dụng ngay trên toàn ứng dụng, giữ ngữ cảnh và bảo đảm nhãn trạng thái có thể hiểu mà không cần phân biệt màu.
- **FR-011** Ghi nhớ riêng giao diện, trạng thái bật/tắt thông báo đẩy và giờ nhận bản tin của khách trên cùng trình duyệt và thiết bị qua các lần mở, đăng nhập và đăng xuất. Thay đổi một lựa chọn không làm đổi các lựa chọn còn lại.

- **FR-012** Dùng Be Vietnam Pro cho giao diện và Noto Sans làm phông dự phòng có chủ đích. Cả hai phải hiển thị đủ chữ tiếng Việt hoa và thường, dấu dựng sẵn và dấu tổ hợp. Kiểm tra trên cả hai giao diện với các độ đậm đang dùng (400, 600, 700, 900) và chữ nghiêng. Khi phông chính tải thành công, chữ tiếng Việt không được tự chuyển sang phông khác. Khi phông chính lỗi, dấu vẫn đúng vị trí, không bị cắt hoặc hiện ô vuông.

- **FR-013** Mỗi tin mới mặc định chưa đọc. Phân biệt hai trạng thái bằng nhãn chữ trong danh sách. Chỉ hiển thị chuông cho người đã đăng nhập, kèm số tin chưa đọc còn hạn của tài khoản khi số này lớn hơn 0. Mở danh sách không thay đổi trạng thái. Mở từng tin đánh dấu riêng tin đó đã đọc. Nút “Đánh dấu tất cả đã đọc” áp dụng cho mọi tin của tài khoản đã ghi nhận khi hệ thống tiếp nhận và chốt thao tác, kể cả tin chưa tải hoặc đến giữa hai lần làm mới. Tin đến sau mốc chốt vẫn chưa đọc. Thử lại cùng thao tác phải giữ mốc cũ. Lưu trạng thái theo tài khoản qua các lần đăng nhập.

- **FR-014** Trong Cài đặt, người đã đăng nhập có thể bật hoặc tắt riêng từng loại trong FR-005 cho tất cả mục yêu thích. Mặc định bật cả 10 loại, lưu theo tài khoản. Loại bị tắt không tạo tin mới trong Thông báo và không gửi tin đẩy cá nhân. Bật lại không gửi bù. Công tắc thông báo đẩy trên thiết bị chỉ chi phối kênh đẩy và không đặt lại lựa chọn từng loại.

### Quy tắc bản tin khách (FR-009)

- Lần đầu bật ở chế độ khách, gợi ý 07:00 và yêu cầu xác nhận giờ Việt Nam. Nếu thiết bị đã bật đẩy khi là thành viên nhưng chưa chọn giờ khách, chờ khách xác nhận giờ trước khi gửi bản tin. Giữ giờ đã chọn qua các lần đổi phiên.
- Chốt tại giờ đã chọn. Lần đầu lấy 24 giờ trước mốc chốt, giới hạn từ lúc trở lại chế độ khách nếu phiên vừa kết thúc trong khoảng này. Các lần sau lấy từ mốc chốt trước đến mốc mới, loại đầu khoảng và gồm cuối khoảng. Sau đăng xuất hoặc hết phiên, chỉ lấy kết quả được xác nhận sau thời điểm trở lại chế độ khách. Không gửi bù khi đổi giờ hoặc đổi phiên, giữ giới hạn một bản tin mỗi ngày trên thiết bị.
- Đếm mỗi trận công khai một lần theo định danh nếu lần xác nhận kết thúc đầu tiên thuộc khoảng trên và trạng thái mới nhất tại mốc chốt vẫn là kết thúc. Dùng tỷ số đã đính chính gần nhất. Không đếm trận hoãn, hủy, chưa kết thúc hoặc chưa xác nhận. Trận đã kết thúc nhưng thiếu tỷ số vẫn tính một trận và ghi “Chưa có dữ liệu” thay cho tỷ số. Nếu thiếu một phần nguồn, ghi “Kết quả chưa đầy đủ”. Không có kết quả đủ điều kiện thì bỏ lượt và vẫn lưu mốc chốt.
- Ví dụ từ 07:00 hôm qua đến 07:00 hôm nay có 12 trận, gồm 10 trận kết thúc, 1 hoãn và 1 đang đá. Trong 10 trận kết thúc có một trận sửa tỷ số hai lần và một trận thiếu tỷ số. Tổng vẫn là 12 − 1 − 1 = 10 trận, gồm 9 trận có tỷ số và 1 trận ghi “Chưa có dữ liệu”. Nếu có hai tin chưa đọc còn hạn, đọc một tin thì còn 2 − 1 = 1 tin chưa đọc.

### Key Entities

- **Mục yêu thích** gắn một tài khoản với đúng trận, đội hoặc giải. Một trận có thể liên quan đến nhiều mục.
- **Sự kiện trận đấu** xác định trận, thay đổi, nguồn, thời điểm xác nhận và thứ tự cập nhật để đối chiếu đính chính.
- **Thông báo cá nhân** gắn người nhận với sự kiện, nội dung, trận cần mở, trạng thái đọc, thời điểm tạo và thời điểm hết hạn.
- **Tùy chọn sự kiện** gắn mỗi tài khoản với trạng thái bật/tắt của từng loại trong FR-005.
- **Cài đặt trên thiết bị** gồm giao diện, lựa chọn nhận tin, giờ nhận bản tin của khách và tình trạng cấp quyền hiện tại.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001** Trong cả 7 tổ hợp chọn một hoặc nhiều mục M, X, G, M luôn đứng trước trận không liên quan trong cùng kết quả lọc và chỉ xuất hiện một lần.
- **SC-002** Với 20 thay đổi hợp lệ khi kết nối ổn định, cả 20 xuất hiện đúng một lần trong Thông báo trong vòng 30 giây từ lúc ứng dụng nhận thay đổi. Không có tin từ bản lặp hoặc bản cũ.
- **SC-003** Qua 10 lần chuyển từ A sang khách rồi B, không lần nào khách hoặc B xem được tin riêng của A hay nhận tin cá nhân mới của A.
- **SC-004** Trên thiết bị hỗ trợ có mạng ổn định và đã cấp quyền, ít nhất 19 trong 20 lần gửi đủ điều kiện cho từng nhóm (mỗi bản tin ngày tính là một lần gửi cho khách) đến thiết bị trong 60 giây từ giờ khách chọn, mốc nhắc trước trận hoặc lúc ứng dụng xác nhận diễn biến khi bật. Không nhận sự kiện mới nào trong 20 lần thử khi tắt.
- **SC-005** Ít nhất 9 trong 10 người thử gồm 5 khách và 5 thành viên tự đổi giao diện, bật rồi tắt nhận tin trong một phút và xác định đúng trạng thái cuối mà không cần trợ giúp.

- **SC-006** Kiểm tra toàn bộ bảng chữ cái tiếng Việt và mọi tổ hợp nguyên âm với sáu thanh ở cả hai dạng Unicode NFC và NFD. Không chấp nhận ký tự thay thế, mất dấu, chồng dấu hoặc đổi phông ngoài dự kiến. Thử thêm “Đội tuyển Việt Nam • Nguyễn Quang Hải • Tỷ số • Giải vô địch” trên lịch, Thông báo và Cài đặt.

- **SC-007** Thử từng loại trong 10 loại sự kiện với cả hai trạng thái trên thiết bị đã bật và cấp quyền đẩy. Trong 20 trường hợp, loại bật tạo đúng một tin mỗi kênh khi sự kiện xảy ra, loại tắt không tạo tin ở cả hai kênh. Với lời nhắc, tính độ trễ từ mốc 15 phút trước giờ đấu. Ghi riêng kết quả trên bộ dữ liệu kiểm thử đủ 20 trường hợp và kết quả Real theo từng loại. Real chỉ đạt đầy đủ khi có bằng chứng nguồn thật cho cả 10 loại và đạt cả 20 trường hợp. Loại thiếu bằng chứng ghi “Chưa đạt”, kể cả quyết định phạt đền.

## Assumptions

- Tận dụng lịch, dữ liệu trận đã xác nhận và quy tắc thời gian của đặc tả 001 cùng tài khoản của 002. Theo dõi giải áp dụng cho các mùa của cùng giải.
- Chưa hỗ trợ xóa tin thủ công.
