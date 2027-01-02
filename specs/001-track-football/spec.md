# Feature Specification: Theo dõi và phân tích kết quả bóng đá

**Feature Branch**: `001-track-football` (mã tính năng Spec Kit, nhánh Git hiện tại là `main`)

**Created**: 2026-12-25

**Status**: Draft

**Input**: Ứng dụng theo dõi, cập nhật và phân tích kết quả bóng đá, gồm lịch thi đấu,
bảng xếp hạng, kết quả, số liệu trận đấu, thông tin đội bóng và cầu thủ.
Tham khảo cách tổ chức tính năng của [Sofascore](https://www.sofascore.com/football).

Người hâm mộ có thể tìm trận muốn xem, theo dõi tỷ số trong chế độ mô phỏng và tìm hiểu
kết quả qua diễn biến, số liệu hai đội, vị trí trên bảng xếp hạng và phong độ gần đây.

## Clarifications

### Session 2026-12-26

- Q: Bản đầu nghiệm thu tỷ số trực tiếp bằng dữ liệu nào? → A: Lịch và kết quả thật, diễn biến trực tiếp mô phỏng có nhãn.
- Q: Bản đầu cần hoàn thành những chức năng nào? → A: Nghiệm thu P1 và P2. P3 dành cho đợt sau.
- Q: Bản đầu cần dữ liệu thật của giải và mùa nào? → A: Premier League, La Liga, Serie A, Bundesliga và Ligue 1, mỗi giải gồm mùa hiện tại và mùa liền trước.
- Q: Mỗi giải và mùa cần tối thiểu bao nhiêu dữ liệu phân tích thật? → A: Ít nhất một trận có diễn biến và thống kê sút của hai đội cùng một hồ sơ cầu thủ có số lần ra sân và bàn thắng. Ghi rõ chỉ số thiếu.
- Q: Người dùng bắt đầu mô phỏng bằng cách nào? → A: Từ lịch mở “Mô phỏng”, chọn kịch bản có sẵn và bấm “Bắt đầu”. Danh sách và chi tiết hiển thị riêng, có thể chạy lại.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Tra lịch, theo dõi trực tiếp và xem kết quả (Priority: P1)

Tôi muốn tra lịch và kết quả thật theo ngày, lọc theo giải và có thể mở chế độ
“Mô phỏng” để theo dõi tỷ số thay đổi theo kịch bản.

**Why this priority**: Người xem tra cứu được trận thật và có thể thử theo dõi
diễn biến ngay cả trong ngày trống lịch.

**Independent Test**: Tra lịch và kết quả hai giải trong hai ngày liên tiếp.
Chạy một kịch bản có trận đang đá, nghỉ giữa hiệp, bị hoãn và kết thúc.
Thử bộ lọc, theo dõi diễn biến và chạy lại kịch bản.

**Acceptance Scenarios**:

1. **Given** lịch có trận ở hai giải, **When** tôi chọn ngày và một giải,
   **Then** chỉ các trận đúng ngày và giải đó xuất hiện theo giờ bắt đầu.
   Trận chưa đá hiển thị giờ hẹn, trận đã kết thúc hiển thị tỷ số cuối.
2. **Given** kịch bản có một trận đang đá và một trận nghỉ giữa hiệp, **When** tôi bật
   “Đang diễn ra”, **Then** tôi thấy cả hai và trận kết thúc tự rời danh sách lọc.
3. **Given** tôi đang xem tỷ số 1–0, **When** có đính chính hủy bàn rồi bản tin
   1–0 cũ đến lại, **Then** tỷ số trở về 0–0 và giữ nguyên cho đến bản tin mới hơn.
4. **Given** lần xác nhận cuối lúc 20:15:00, **When** đến 20:17:01 vẫn chưa có
   xác nhận tiếp theo, **Then** tôi thấy cảnh báo trễ bên cạnh tỷ số và giờ cập nhật.
   Khi kết nối phục hồi, cảnh báo biến mất sau khi trạng thái được xác nhận lại.
5. **Given** hôm nay không có trận thật, **When** tôi mở “Mô phỏng” từ lịch, chọn
   kịch bản và bấm “Bắt đầu”, **Then** tôi thấy danh sách và chi tiết riêng có nhãn
   “Mô phỏng”. Khi quay lại lịch thật, danh sách vẫn trống.
6. **Given** kịch bản đã kết thúc, **When** tôi bấm “Chạy lại”, **Then** thời gian,
   tỷ số và diễn biến trở về trạng thái đầu rồi chạy theo cùng thứ tự sự kiện.
7. **Given** tôi đã chọn một giải, **When** tôi chọn ngày ngoài phạm vi hai mùa,
   **Then** tôi thấy “Ngày nằm ngoài phạm vi dữ liệu”, khoảng ngày hỗ trợ và
   có thể chọn ngày khác mà vẫn giữ giải đã chọn.

### User Story 2 - Xem diễn biến và so sánh hai đội (Priority: P2)

Tôi muốn biết ai ghi bàn, bước ngoặt xảy ra khi nào và đội nào tạo ra nhiều
cú sút trúng đích hơn, kể cả khi đội đó thua trận.

**Why this priority**: Những số liệu này giúp người xem phân tích kết quả sau khi biết tỷ số.

**Independent Test**: Mở trực tiếp một trận mẫu có bàn thắng, thẻ, thay người,
một bàn bị hủy và thống kê khác nhau giữa hai đội.

**Acceptance Scenarios**:

1. **Given** trận có bàn ở phút 45+2 và một lần thay người ở phút 50,
   **When** tôi mở diễn biến, **Then** các sự kiện xuất hiện đúng thứ tự,
   kèm đội và cầu thủ liên quan. Bàn bị hủy có nhãn riêng và không cộng vào tỷ số.
2. **Given** đội nhà sút trúng đích 6 lần, đội khách 3 lần, cả hai có 0 thẻ đỏ và thiếu số liệu
   kiểm soát bóng, **When** tôi xem thống kê, **Then** tôi đọc được 6 và 3
   dưới đúng tên đội, số thẻ đỏ là 0, còn chỉ số thiếu ghi “Chưa có dữ liệu”.
3. **Given** tôi mở trận từ lịch đã lọc, **When** tôi quay lại,
   **Then** ngày, giải, bộ lọc và vị trí cuộn được khôi phục nếu trận còn trong danh sách.

### User Story 3 - Tra bảng xếp hạng theo giải và mùa (Priority: P2)

Tôi muốn biết đội mình quan tâm đứng thứ mấy, có bao nhiêu điểm và kém đội
xếp ngay trên bao nhiêu điểm trong cùng mùa.

**Why this priority**: Thứ hạng cho thấy vị trí của đội trong cả giải đấu.

**Independent Test**: Mở hai mùa của từng giải được hỗ trợ và đối chiếu thứ hạng.
Dùng bộ dữ liệu kiểm thử riêng có hai bảng để kiểm tra chuyển bảng.

**Acceptance Scenarios**:

1. **Given** hai đội cùng điểm, **When** tôi mở bảng của mùa đang chọn,
   **Then** thứ tự khớp với bảng chính thức, kể cả khi đội có hiệu số thấp hơn đứng trước.
2. **Given** tôi đang xem bảng A, **When** tôi đổi sang bảng B hoặc mùa khác,
   **Then** tên bảng, mùa, danh sách đội, số trận và điểm đều thuộc lựa chọn mới.
3. **Given** trận vừa kết thúc nhưng bảng chưa cập nhật, **When** tôi mở bảng,
   **Then** tôi thấy thời điểm xác nhận bảng gần nhất và số điểm đã công bố.

### User Story 4 - Tra đội bóng, cầu thủ và phong độ (Priority: P2)

Tôi muốn tìm đội, xem các trận gần đây và mở hồ sơ một cầu thủ để biết
đóng góp của cầu thủ đó trong giải và mùa đang xem.

**Why this priority**: Hồ sơ cung cấp bối cảnh cho số liệu của một trận đơn lẻ.

**Independent Test**: Dùng đội mẫu có sáu kết quả, hai cầu thủ trùng tên và
một cầu thủ từng chơi cho hai đội trong cùng mùa.

**Acceptance Scenarios**:

1. **Given** hai cầu thủ trùng tên, **When** tôi tìm kiếm, **Then** kết quả
   cho biết đội và vị trí để tôi chọn đúng hồ sơ.
2. **Given** đội có sáu trận đã kết thúc trong giải, **When** tôi xem phong độ,
   **Then** chỉ năm trận mới nhất được tính theo góc nhìn của đội, kể cả khi đá sân khách.
3. **Given** một cầu thủ ghi 2 bàn cho đội A và 3 bàn cho đội B cùng mùa,
   **When** tôi mở hồ sơ từ đội B, **Then** tôi thấy 3 bàn trong phạm vi đội B
   và có thể chuyển sang đội A để xem 2 bàn.
4. **Given** tôi mở một đội từ bảng xếp hạng, **When** tôi chọn trận sắp tới
   của đội, **Then** tôi thấy hai đội, giải và giờ thi đấu của đúng trận đó.
5. **Given** một đội và một giải có chung một phần tên, **When** tôi nhập phần tên đó
   bằng chữ thường, **Then** tôi thấy cả hai kết quả có nhãn phân biệt và có thể
   mở đúng hồ sơ đội hoặc bảng xếp hạng của giải.

### User Story 5 - Lưu đội và trận yêu thích (Priority: P3)

Sau khi đăng nhập, tôi muốn xem nhanh những trận mình theo dõi trong ngày, kể cả khi chúng thuộc nhiều giải.

**Why this priority**: Đây là tiện ích đề xuất cho người xem thường xuyên, có thể
triển khai sau các luồng tra cứu và phân tích.

**Independent Test**: Đăng nhập, lưu một đội và một trận có đội đó tham gia, sau đó mở lại
ứng dụng trên cùng thiết bị và đăng nhập cùng tài khoản trên thiết bị thứ hai.

**Acceptance Scenarios**:

1. **Given** tôi đã lưu cả đội và trận, **When** mở mục yêu thích đúng ngày,
   **Then** trận chỉ xuất hiện một lần.
2. **Given** trận vẫn thuộc đội yêu thích, **When** tôi bỏ lưu riêng trận,
   **Then** trận vẫn hiện qua đội và chỉ biến mất khi tôi bỏ lưu cả đội.

### Edge Cases

- Phạm vi lịch của từng giải chạy liên tục từ ngày bắt đầu mùa liền trước đến
  ngày kết thúc mùa hiện tại, tính cả hai đầu và kỳ nghỉ giữa mùa. Tính cả ngày
  thi đấu thực tế của các trận thuộc hai mùa theo múi giờ người xem. Khi xem tất cả
  giải, ngày hợp lệ nếu thuộc phạm vi ít nhất một giải.
- Ngày ngoài phạm vi hiển thị “Ngày nằm ngoài phạm vi dữ liệu” và cho đổi ngày.
  Nếu ngày hợp lệ đã có dữ liệu nhưng không có trận, hiển thị “Không có trận phù hợp”
  và cho phép xóa lọc. Nếu chưa xác định được phạm vi hoặc tải thất bại và chưa
  có dữ liệu, hiển thị lỗi kèm thao tác thử lại.
- Ngày trong mùa có thể chưa được công bố lịch. Nếu chưa có bản xác nhận,
  ghi “Lịch chưa được xác nhận”, cho thử lại và vẫn cho mở mô phỏng.
  Khi xem nhiều giải, giữ các trận đã biết và nêu những giải chưa xác nhận.
  Chỉ kết luận không có trận khi mọi giải trong phạm vi đã xác nhận ngày đó.
- Trận bắt đầu lúc 23:50 vẫn thuộc lịch ngày bắt đầu sau nửa đêm. Bộ lọc theo ngày
  dùng múi giờ hiển thị. Khi trận đổi ngày, chuyển trận sang lịch mới, giữ dấu yêu thích.
- Trận hoãn chưa có lịch mới vẫn nằm ở ngày dự kiến với nhãn “Hoãn”. Trận bị hủy
  hoặc tạm dừng phải có nhãn riêng, không được tính là trận hoàn tất.
- Với trận kết thúc sau loạt luân lưu, trình bày riêng tỷ số sau thời gian thi đấu
  và kết quả luân lưu, ví dụ “1–1, luân lưu 4–3”.
- Nếu giải chỉ có vòng loại trực tiếp, giải thích giai đoạn này không có bảng xếp hạng.
  Nếu bộ lọc loại bỏ trận vừa xem, khi quay lại giữ bộ lọc và đưa người xem về đầu danh sách.
- Khi đội mới đá ba trận, hiển thị “3 trận gần nhất”. Khi chưa đá trận nào,
  ghi “Chưa có trận hoàn tất” và để trống phần tổng hợp phong độ.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Hỗ trợ Premier League, La Liga, Serie A, Bundesliga và Ligue 1.
  Mỗi giải có lịch và kết quả thật cho mùa hiện tại và mùa liền trước.
  Mở lịch ở ngày hiện tại theo múi giờ thiết bị, ghi rõ múi giờ,
  cho chọn ngày và lọc theo giải. Nhóm trận theo giải, sắp theo giờ bắt đầu tăng dần
  trong mỗi nhóm. Từ lịch, kể cả ngày trống, cho mở “Mô phỏng”, chọn kịch bản
  có sẵn, bấm “Bắt đầu” hoặc chạy lại từ đầu.
- **FR-002**: Mỗi trận phải có hai đội, giờ bắt đầu khi đã xác định, trạng thái
  bằng chữ và tỷ số khi có kết quả hoặc khi mô phỏng đang chạy. Chỉ hiện phút
  thi đấu hiện tại khi kịch bản mô phỏng cung cấp. Diễn biến của trận thật vẫn
  hiển thị phút xảy ra từng sự kiện theo FR-006.
  Trong danh sách mô phỏng, cho chuyển giữa “Tất cả” và “Đang diễn ra”. Bộ lọc
  “Đang diễn ra” gồm các hiệp đấu, nghỉ giữa hiệp, hiệp phụ và luân lưu đang diễn ra.
- **FR-003**: Tách danh sách và chi tiết mô phỏng khỏi lịch thật. Hiển thị nhãn
  “Mô phỏng” trên cả hai màn hình. Mỗi lần chạy phải độc lập với lần chạy trước
  và với kết quả, bảng xếp hạng, phong độ và thống kê thật. Khi kết nối bình thường,
  tự cập nhật danh sách và chi tiết mô phỏng trong vòng 30 giây từ khi nhận thay đổi
  hợp lệ. Dùng thứ tự phiên bản trong từng lần chạy để bỏ bản tin cũ, loại trùng
  và áp dụng đính chính mới nhất cho cả tỷ số và sự kiện.
- **FR-004**: Hiển thị giờ xác nhận gần nhất của trận đang mô phỏng. Cảnh báo ngay khi
  phát hiện mất kết nối hoặc khi quá 120 giây chưa xác nhận lại. Giữ dữ liệu cuối
  và tự đồng bộ khi phục hồi. Phân biệt lỗi tải lần đầu với danh sách rỗng.
- **FR-005**: Cho mở trận từ lịch và hồ sơ đội. Bổ sung lối vào từ danh sách yêu thích
  ở P3. Khi quay lại phải khôi phục bộ lọc, ngày và vị trí theo quy tắc ở mục Edge Cases.
- **FR-006**: Chi tiết trận phải hiển thị diễn biến theo thời gian gồm bàn thắng,
  bàn bị hủy, thẻ và thay người khi có, kèm phút kể cả bù giờ, đội và cầu thủ liên quan.
  Tách tỷ số luân lưu khỏi số bàn trong thời gian thi đấu.
- **FR-007**: Đặt cạnh nhau số liệu toàn trận của hai đội về kiểm soát bóng (%),
  số cú sút, sút trúng đích, phạt góc và số thẻ vàng, đỏ. Ghi “Chưa có dữ liệu”
  cho từng giá trị thiếu. Giá trị 0 đã xác nhận phải hiện là 0.
  Trong mỗi giải và mùa, phải có ít nhất một trận thật đã kết thúc có diễn biến,
  số cú sút trúng đích của cả hai đội trên cùng trận. Tổng sút có thể thiếu ở từng đội
  nếu nguồn không cung cấp trực tiếp. Không cộng các thành phần để suy ra tổng.
- **FR-008**: Cho chọn giải, mùa và bảng nếu có. Hiển thị thời điểm cập nhật,
  thứ hạng chính thức, đội, số trận, thắng, hòa, thua, bàn thắng, bàn thua, hiệu số
  và điểm. Dùng bảng được công bố gần nhất, kể cả khi có án trừ điểm.
  Nếu nguồn chỉ cung cấp hai số bàn, hiệu số bằng bàn thắng trừ bàn thua.
  Ví dụ 41 bàn thắng và 11 bàn thua cho hiệu số +30, đảo lại là −30.
  Nếu thiếu hiệu số và thiếu một trong hai số bàn, ghi “Chưa có dữ liệu”.
  Không dùng hiệu số tự tính để đổi thứ hạng chính thức.
- **FR-009**: Tìm giải, đội và cầu thủ theo một phần tên, bỏ qua khác biệt hoa thường.
  Kết quả phải ghi loại đối tượng và cho mở đúng trang. Với cầu thủ, hiển thị thêm
  đội và vị trí khi có.
- **FR-010**: Hồ sơ đội phải có tên, giải, mùa, đội hình, lịch sắp tới, kết quả
  và phong độ. Đội hình theo mùa gồm cầu thủ đăng ký cho đội trong giải đó
  từ đầu mùa đến mốc xác nhận, kể cả người đã chuyển đội và chưa ra sân.
  Khi thiếu danh sách đăng ký, cho phép hiển thị những cầu thủ đã xác minh bằng
  ID trong đội hình xuất phát hoặc dự bị của trận đã kết thúc đúng đội, giải và mùa.
  Ghi rõ “Đội hình chưa đầy đủ”, kể cả khi đội chưa có mẫu. Không suy ra số lần ra sân.
  Cho mở hồ sơ cầu thủ từ đội hình và chi tiết trận từ lịch hoặc kết quả.
- **FR-011**: Tính phong độ bằng tối đa năm trận hoàn tất gần nhất trong giải và mùa
  đã chọn, xếp mới nhất trước. Tính thắng, hòa, thua theo kết quả cuối cùng của đội,
  kể cả luân lưu. Ví dụ đội thắng luân lưu, hòa, thua và thắng hai trận còn lại
  có tổng 3 thắng, 1 hòa, 1 thua.
- **FR-012**: Hồ sơ cầu thủ phải có tên, vị trí, đội và số lần ra sân, bàn thắng,
  kiến tạo theo đội, giải và mùa đã chọn. Cho chuyển đội nếu cầu thủ đã thi đấu cho
  nhiều đội trong cùng giải và mùa. Áp dụng quy tắc dữ liệu thiếu của FR-007.
  Mỗi giải và mùa phải có ít nhất một hồ sơ thật có số lần ra sân và số bàn thắng.
- **FR-013** (P3): Chỉ người đã đăng nhập được xem và quản lý danh sách đội, trận yêu thích của mình. Đồng bộ theo tài khoản khi đăng nhập, mở hoặc tải lại trang liên quan. Mục yêu thích
  theo ngày phải hiển thị một lần mỗi trận được lưu riêng hoặc có đội đã lưu tham gia.

### Key Entities

- **Giải, mùa và bảng đấu** xác lập phạm vi của lịch, bảng xếp hạng và thống kê.
- **Trận đấu** gắn hai đội với giải, mùa, giờ bắt đầu, trạng thái, tỷ số và lần xác nhận.
- **Kịch bản mô phỏng** gồm các trận mẫu, trạng thái ban đầu và chuỗi cập nhật
  có thứ tự. Mỗi lần chạy có tiến trình và lịch sử sự kiện riêng.
- **Sự kiện trận đấu** ghi thời điểm, loại diễn biến, đội, người liên quan và đính chính.
- **Thống kê trận đấu** ghi giá trị, đơn vị và tình trạng dữ liệu của mỗi chỉ số theo đội.
- **Bảng xếp hạng** ghi thứ tự và thành tích các đội tại một thời điểm công bố.
- **Đội bóng và cầu thủ** liên hệ qua thời gian thi đấu cho đội, giải và mùa.
- **Mục yêu thích** ghi đội hoặc trận đã chọn theo từng tài khoản, dùng chung giữa các thiết bị của chủ tài khoản.

## Success Criteria *(mandatory)*

### Measurable Outcomes

Bản đầu phải đáp ứng các câu chuyện 1–4 (P1 và P2), phần áp dụng cho bản đầu của
FR-001 đến FR-012 và các tiêu chí SC-001 đến SC-006. Các hành vi liên quan đến
mục yêu thích, gồm câu chuyện 5, FR-013 và SC-007, được nghiệm thu riêng ở P3.

Dùng bộ mẫu cố định để kiểm thử các tình huống đặc biệt và đo thao tác người dùng.
Đối chiếu riêng dữ liệu thật của 10 cặp giải và mùa. Ghi kết quả từng phần độc lập
và chỉ kết luận đạt khi hoàn thành mọi phần áp dụng cho tiêu chí đó.

- **SC-001**: Ít nhất 9 trong 10 người dùng thử tìm đúng giờ hoặc kết quả của trận
  được chỉ định trong vòng 30 giây từ khi mở lịch, không cần trợ giúp.
  Với mỗi tổ hợp giải và mùa trong FR-001 (10/10), tra được lịch và đối chiếu đúng
  ít nhất một kết quả đã công bố với nguồn thật.
- **SC-002**: Bắt đầu và chạy lại cùng một kịch bản từ lịch ngày trống. Cả hai lần
  phải có cùng trạng thái đầu, cùng thứ tự sự kiện và nhãn “Mô phỏng” ở danh sách
  lẫn chi tiết. Đối chiếu lịch và kết quả với nguồn thật trước và sau thử nghiệm.
  Không có trận hay tỷ số mô phỏng nào xuất hiện trong dữ liệu thật.
  Khi kết nối bình thường, đo riêng từng cập nhật trong 20 cập nhật hợp lệ.
  Với mỗi cập nhật, cả danh sách và chi tiết phải hiển thị đúng trong tối đa 30 giây
  kể từ lúc nhận. Khi phát lại bản tin cũ sau đính chính, số lần ghi đè sai bằng 0.
- **SC-003**: Cả ba tình huống mất kết nối, quá hạn xác nhận và phục hồi đều cho
  đúng cảnh báo theo FR-004. Người xem luôn thấy thời điểm xác nhận cuối nếu đã có dữ liệu.
- **SC-004**: Ít nhất 8 trong 10 người dùng thử xác định đúng đội sút trúng đích
  nhiều hơn và phân biệt được một chỉ số thiếu với giá trị 0 trong vòng một phút.
  Cả 10 tổ hợp giải và mùa đều phải có một trận đạt mức tối thiểu ở FR-007.
  Đối chiếu diễn biến, hai số sút trúng đích và từng tổng sút nếu có với nguồn thật.
- **SC-005**: Cả bốn trường hợp bằng điểm, trừ điểm, đổi mùa và đổi bảng đều khớp
  với bảng đối chiếu. Kiểm tra chuyển mùa ở cả năm giải bằng bảng chính thức.
  Trường hợp chuyển bảng dùng mẫu kiểm thử riêng, không yêu cầu thêm giải đấu.
- **SC-006**: Ít nhất 8 trong 10 người dùng thử tìm đúng cầu thủ trùng tên, đọc đúng
  số bàn theo đội và xác định số trận thắng gần đây của đội trong vòng hai phút.
  Ở cả 10 tổ hợp giải và mùa, đối chiếu số lần ra sân và số bàn thắng của ít nhất
  một hồ sơ theo FR-012 với nguồn thật.
- **SC-007**: Khi nghiệm thu P3, cả ba thao tác lưu trùng qua đội và trận, mở lại
  ứng dụng và bỏ lưu lần lượt phải cho đúng danh sách ở cả hai kịch bản của câu chuyện 5.

## Assumptions

- Người dùng đọc tiếng Việt và có thể tra cứu mà không cần đăng nhập. Mục yêu thích
  ở P3 yêu cầu đăng nhập và đồng bộ theo tài khoản giữa các thiết bị.
  Xem [điều kiện truy cập và nghiệm thu bổ sung](../002-restrict-favorites/spec.md).
- Nguồn thật cung cấp lịch và kết quả. Trong bản đầu, luồng trực tiếp dùng dữ liệu
  mô phỏng có thứ tự phiên bản, trạng thái trận và mốc xác nhận. Mốc 30 giây tính
  từ lúc nhận thay đổi trong luồng mô phỏng.
- Các ngưỡng 30 giây, 120 giây và phạm vi năm trận là đề xuất ban đầu để nghiệm thu.
  Việc nhập và duyệt kết quả thủ công nằm ngoài phạm vi bản này.
- Phân tích trong bản đầu gồm so sánh thống kê, vị trí trên bảng và phong độ.
  Dự đoán kết quả, chấm điểm cầu thủ và thông báo đẩy dành cho đợt đặc tả sau.
