# Feature Specification: Chỉ lưu đội và trận yêu thích khi đã đăng nhập

**Feature Branch**: `main`
**Created**: 2026-12-29
**Status**: Bản nháp
**Input**: “Tính năng lưu đội và trận yêu thích chỉ dành cho người dùng đã đăng nhập.”

Đặc tả này bổ sung điều kiện truy cập cho câu chuyện 5, FR-013 và SC-007
của [đặc tả theo dõi bóng đá](../001-track-football/spec.md). Mục yêu thích
vẫn thuộc P3 của sản phẩm. Các mức ưu tiên dưới đây áp dụng riêng cho tính năng này.

## Clarifications

### Session 2026-12-29

- Q: Người dùng tạo tài khoản và đăng nhập thế nào? → A: Tự đăng ký và đăng nhập bằng email và mật khẩu.
- Q: Khi nào các thiết bị nhận thay đổi? → A: Lưu theo tài khoản, đồng bộ khi đăng nhập, mở lại hoặc tải lại trang liên quan.
- Q: Khi nào cần xác minh email? → A: Bắt buộc xác minh trước lần đăng nhập đầu tiên.
- Q: Khi quên mật khẩu thì xử lý thế nào? → A: Đặt lại qua liên kết dùng một lần gửi tới email đã xác minh, kết thúc mọi phiên cũ khi thành công.
- Q: Xử lý mất mạng và sửa đồng thời thế nào? → A: Chỉ lưu trực tuyến, giữ thay đổi độc lập và lấy xác nhận cuối cho từng mục.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Khách tra cứu và được hướng dẫn đăng nhập (Priority: P1)

Tôi muốn xem bóng đá tự do và biết cần làm gì khi muốn lưu một đội hoặc trận.

**Why this priority** — Khách cần biết vì sao thao tác lưu chưa thành công.

**Independent Test** — Khi chưa đăng nhập, mở lịch đã lọc theo giải, chọn một
trận và một đội rồi lần lượt thử lưu từng mục.

**Acceptance Scenarios**

1. **Given** tôi là khách, **When** tôi mở lịch, kết quả, chi tiết trận hoặc hồ sơ đội,
   **Then** tôi vẫn xem được nội dung công khai.
2. **Given** tôi chưa đăng nhập, **When** tôi chọn lưu đội, lưu trận hoặc mở mục yêu thích,
   **Then** tôi thấy lời mời đăng nhập, không thấy danh sách riêng và chưa lưu gì.
3. **Given** tôi vừa được mời đăng nhập, **When** tôi hủy hoặc đăng nhập thất bại,
   **Then** tôi có thể quay lại đúng nội dung, ngày, bộ lọc và vị trí trước đó.
4. **Given** tôi chọn đăng nhập từ lời mời, **When** đăng nhập thành công,
   **Then** tôi trở lại đúng ngữ cảnh và có thể chủ động chọn lưu lần nữa.
5. **Given** tôi chưa có tài khoản, **When** tôi mở thư đăng ký, tự đặt mật khẩu khi xác minh rồi đăng nhập bằng
   email và mật khẩu đã chọn, **Then** tôi có thể lưu đội và trận vào danh sách riêng.
6. **Given** email đã đăng ký, **When** tôi đăng ký lại hoặc nhập sai mật khẩu,
   **Then** tôi vẫn là khách, không thấy dữ liệu riêng và có thể thử đăng nhập lại.
7. **Given** tôi đã đăng ký nhưng chưa xác minh, **When** tôi thử đăng nhập,
   **Then** tôi chưa được đăng nhập, được hướng dẫn kiểm tra thư và có thể yêu cầu gửi lại.
8. **Given** tôi nhận thư đăng ký ngoài dự kiến, **When** tôi chỉ mở thư hoặc bỏ qua,
   **Then** không ai được cấp phiên. Tôi có thể tự yêu cầu liên kết mới và hoàn tất
   trên thiết bị khác bằng mật khẩu do tôi đặt.

### User Story 2 - Quản lý danh sách của mình (Priority: P1)

Khi đã đăng nhập, tôi muốn tìm lại các trận đã lưu và các trận của đội tôi theo dõi.

**Why this priority** — Đây là giá trị chính của mục yêu thích.

**Independent Test** — Dùng tài khoản A, đội X và trận M có X tham gia vào ngày D.
Bắt đầu với tài khoản có danh sách trống.

**Acceptance Scenarios**

1. **Given** A đã đăng nhập, **When** A lưu X và M rồi mở lại ứng dụng với cùng tài khoản,
   **Then** ngày D có đúng một M và cả X lẫn M đều được đánh dấu đã lưu.
2. **Given** A đã lưu X và M, **When** A bỏ lưu M, **Then** M còn hiện qua X
   nhưng không còn dấu lưu riêng. Khi A bỏ lưu X, M biến mất khỏi mục yêu thích.
3. **Given** A chỉ lưu M, **When** A mở ngày D rồi bỏ lưu M,
   **Then** danh sách chuyển từ một trận sang trống và lịch công khai vẫn có M.
4. **Given** A đã lưu X và M trên điện thoại, **When** A đăng nhập trên máy tính,
   **Then** cả hai dấu đã lưu xuất hiện. Nếu A bỏ lưu M trên máy tính rồi tải lại
   trang trên điện thoại, chỉ X còn dấu đã lưu và M vẫn hiện qua X.

### User Story 3 - Giữ riêng tư khi đổi người dùng (Priority: P1)

Tôi muốn người dùng tiếp theo trên cùng thiết bị không thể xem hoặc sửa lựa chọn của tôi.

**Why this priority** — Đăng xuất và hết phiên phải chấm dứt quyền truy cập cá nhân.

**Independent Test** — Chuẩn bị A đã lưu X và M, B có danh sách trống.
Lần lượt dùng A, khách, B rồi A trên cùng thiết bị.

**Acceptance Scenarios**

1. **Given** A đang xem yêu thích, **When** A đăng xuất hoặc phiên hết hạn,
   **Then** danh sách và dấu đã lưu của A biến mất, kể cả khi quay lại trang trước.
2. **Given** B đăng nhập sau A, **When** B mở danh sách và lưu riêng M,
   **Then** B chỉ thấy lựa chọn của mình. Khi A đăng nhập lại, A vẫn có cả X và M.
3. **Given** A đang xem X hoặc M, **When** phiên hết hạn trước khi lưu hoặc bỏ lưu,
   **Then** thao tác bị từ chối, ứng dụng yêu cầu đăng nhập lại và danh sách cũ được giữ nguyên.
4. **Given** A đăng nhập trên hai thiết bị và đã lưu X, **When** A đặt lại mật khẩu
   qua email, **Then** cả hai phiên cũ và mật khẩu cũ mất hiệu lực. Đăng nhập bằng
   mật khẩu mới vẫn thấy X. Dùng lại liên kết không thể đổi mật khẩu lần nữa.

### Edge Cases

- Khi thư xác minh chưa đến, liên kết đã dùng hoặc hết hạn, không cấp phiên.
  Cho phép yêu cầu gửi lại nếu tài khoản vẫn chờ xác minh. Lỗi gửi thư không làm mất đăng ký.
- Khi mở thẳng mục yêu thích hoặc dùng trang còn mở sau khi đổi tài khoản,
  kiểm tra lại quyền trước khi hiện dữ liệu hoặc thay đổi danh sách. Không chuyển
  thao tác đang chờ của A sang B.
- Nếu có lựa chọn cũ không xác định được chủ sở hữu, không hiển thị hoặc tự gán
  chúng cho người đăng nhập tiếp theo.
- Hai đội trùng tên được phân biệt theo đúng đội đã chọn. Nếu trận đổi ngày,
  giữ dấu lưu và chỉ hiện ở ngày mới theo múi giờ của lịch.
- Nếu điện thoại lưu X còn máy tính lưu M, sau khi tải lại cả hai phải thấy X và M.
  Nếu hệ thống xác nhận lưu M rồi xác nhận bỏ lưu M, chỉ X còn dấu đã lưu.
- Khi mất mạng trước khi bỏ lưu X, báo chưa lưu thay đổi. Kết nối lại không tự bỏ X.
  Nếu mất kết nối khi chờ xác nhận, yêu cầu tải lại để kiểm tra trước khi thử lại.
- Nếu không lưu được thay đổi, thông báo bằng chữ, giữ lựa chọn đã xác nhận
  gần nhất và cho phép thử lại mà không tạo bản sao.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001** Khách vẫn tra cứu được toàn bộ nội dung công khai của P1 và P2.
- **FR-002** Chỉ người đang đăng nhập mới được xem danh sách, xem dấu đã lưu,
  lưu hoặc bỏ lưu đội và trận của chính mình tại mọi điểm truy cập.
- **FR-003** Khi khách yêu cầu dùng mục yêu thích, mời đăng nhập và cho phép
  quay lại đúng ngữ cảnh. Sau đăng nhập, chỉ lưu khi người dùng chọn lại thao tác.
- **FR-004** Lưu một danh sách chung cho mỗi tài khoản trên mọi thiết bị. Khi đăng nhập,
  mở hoặc tải lại trang liên quan, cập nhật cả danh sách và dấu đã lưu từ các thay đổi
  đã xác nhận. Không tự nhận các lựa chọn vô chủ. Cho xem và bỏ từng mục đã lưu
  kể cả ngày không có trận. Phân biệt đội trùng tên theo giải và mùa. Mục ngừng
  công bố có nhãn “Không còn khả dụng”, vẫn bỏ lưu được.
- **FR-005** Mỗi trận hiện một lần vào đúng ngày nếu được lưu riêng hoặc có ít nhất
  một đội đã lưu tham gia. Bỏ một lựa chọn không xóa các lựa chọn khác.
- **FR-006** Chặn ngay truy cập và thao tác chưa được chấp nhận khi phiên mất hiệu lực.
  Ẩn dữ liệu riêng ngay khi đăng xuất tại chỗ, hết hạn hoặc đổi tài khoản. Khi thu hồi
  từ xa, ẩn trong tối đa 30 giây trên mọi màn hình đang hiện, kể cả dấu lưu trên lịch.
  Khi trở lại trang hoặc không xác nhận được phiên, che dữ liệu riêng đến khi kiểm tra xong.
  Vẫn cho xem nội dung công khai.
- **FR-007** Thể hiện bằng chữ trạng thái đã lưu, chưa lưu, yêu cầu đăng nhập
  hoặc lỗi lưu. Khi lỗi, giữ trạng thái đã xác nhận và cho phép thử lại.
- **FR-008** Cho phép khách tự đăng ký bằng email và mật khẩu từ lời mời đăng nhập.
  Mỗi email chỉ có một tài khoản. Đăng ký trùng không thay đổi tài khoản hiện có.
  Chỉ cấp phiên khi đăng nhập hợp lệ. Người dùng có thể chủ động đăng xuất.
- **FR-009** Nhận email trước, gửi liên kết dùng một lần. Chỉ người có liên kết
  hợp lệ mới được đặt mật khẩu ban đầu khi chủ động hoàn tất xác minh. Chỉ cho phép
  đăng nhập sau khi xác minh thành công. Gửi lại thành công làm mất hiệu lực liên kết cũ.
  Yêu cầu chờ quá 48 giờ hết hiệu lực, cho đăng ký lại. Gửi lại không gia hạn
  thời gian chờ và lỗi gửi không làm mất liên kết trước còn hạn.
  Xác minh xong vẫn phải đăng nhập bằng email và mật khẩu.
- **FR-010** Khi chọn “Quên mật khẩu”, hiển thị cùng một thông báo dù email có
  tài khoản hay chưa. Chỉ gửi liên kết đặt lại dùng một lần tới email đã xác minh.
  Liên kết hết hạn hoặc đã dùng không thay đổi tài khoản. Khi đặt lại thành công,
  kết thúc mọi phiên trên mọi thiết bị, giữ danh sách và yêu cầu đăng nhập lại.
- **FR-011** Chỉ lưu hoặc bỏ lưu khi có mạng. Không tự gửi lại thao tác ngoại tuyến.
  Thay đổi mỗi đội hoặc trận độc lập. Với cùng một mục của cùng tài khoản,
  thao tác được hệ thống xác nhận sau cùng quyết định trạng thái khi đồng bộ.

### Key Entities

- **Tài khoản** có email duy nhất và trạng thái chờ xác minh hoặc đã xác minh.
- **Phiên đăng nhập** xác định tài khoản đang sử dụng và thời gian có quyền truy cập.
- **Lựa chọn yêu thích** thuộc duy nhất một tài khoản, dùng chung giữa các thiết bị, gắn với
  đúng một đội hoặc trận cụ thể, độc lập với tên hiển thị và ngày thi đấu.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001** Trong cả 6 lần thử lưu, bỏ lưu và xem dấu đã lưu cho hai loại đối tượng
  khi chưa đăng nhập, không lần nào làm lộ lựa chọn hoặc thay đổi danh sách.
- **SC-002** Cả 4 kịch bản của câu chuyện 2 cho đúng danh sách và không có trận trùng.
- **SC-003** Qua 10 lần chuyển từ A sang khách, sang B rồi trở lại A trên cùng thiết bị,
  không lần nào người dùng xem hoặc thay đổi được lựa chọn của người khác.
  Đo riêng thời hạn FR-006 trên lịch, chi tiết trận, hồ sơ đội và trang yêu thích.
- **SC-004** Ít nhất 9 trong 10 người thử nhận ra yêu cầu đăng nhập, đăng nhập bằng
  tài khoản đã xác minh và lưu đúng mục trong một phút kể từ lần chọn lưu đầu tiên,
  không cần trợ giúp.
- **SC-005** Thử lưu và bỏ lưu cả đội lẫn trận theo hai chiều giữa hai thiết bị.
  Cả 8 thay đổi phải hiển thị đúng ngay lần mở hoặc tải lại thành công đầu tiên.
- **SC-006** Kiểm tra trọn vẹn hai luồng đăng ký và khôi phục. Cả hai phải cho phép
  đăng nhập với thông tin hợp lệ, từ chối liên kết đã dùng hoặc hết hạn và đáp ứng
  câu chuyện 1 (kịch bản 5–8) cùng câu chuyện 3 (kịch bản 4).

## Assumptions

- Cần có khả năng gửi và nhận thư xác minh và đặt lại mật khẩu khi nghiệm thu.
  Đăng nhập qua tài khoản bên thứ ba nằm ngoài phạm vi.
- Trang đang mở không cần tự cập nhật khi thiết bị khác thay đổi lựa chọn.
  Đăng nhập thành công không tự thực hiện thao tác đã bị từ chối.
