# Biên bản nghiệm thu Phase 7

Ngày 28/12/2026 · [Đặc tả](spec.md) · [Cách chạy](quickstart.md) · [Công việc](tasks.md)

**Chưa đủ điều kiện nghiệm thu bản đầu.** Gói API-Football từ chối bảng xếp hạng của cả 10 cặp. Chưa tổ chức thử nghiệm với người dùng. Các kết quả trên bộ mẫu dưới đây chỉ xác nhận hành vi ứng dụng.

## SC-001 đến SC-006

| Mã | Kiểm tra tự động với mẫu cố định | Đối chiếu thật | Thử nghiệm với người dùng | Kết luận |
|---|---|---|---|---|
| SC-001 | Lịch hai giải, trận 23:50, ngày biên, hoãn, múi giờ và lọc ngày | Chưa xác minh kết quả của 10 cặp | Chưa đo, cần 9/10 trong 30 giây | Chờ |
| SC-002 | Hai lượt 20 cập nhật trên từng màn hình. Có hủy bàn 1–0 về 0–0, bỏ bản trùng, cũ và sai phiên. Lịch mẫu trước và sau giữ nguyên | Chưa đối chiếu lịch và kết quả trước, sau mô phỏng | Không yêu cầu | Chờ |
| SC-003 | Báo mất kết nối, giữ mốc xác nhận, giây 120 chưa trễ, giây 121 báo trễ, phục hồi khi nhận bản mới | Không yêu cầu | Không yêu cầu | Đạt |
| SC-004 | Hà Nội sút trúng đích 6, Hải Phòng 3. Hai đội 0 thẻ đỏ, thiếu tỷ lệ kiểm soát bóng | Chưa xác minh diễn biến và 4 số về sút trên cùng trận của từng cặp | Chưa đo, cần 8/10 trong 60 giây | Chờ |
| SC-005 | Bằng điểm, trừ điểm, đổi mùa, đổi bảng, về đúng bảng B | Chưa đối chiếu thứ tự và điểm hai mùa của 5 giải | Không yêu cầu | Chờ |
| SC-006 | Phân biệt hai Minh Quân. Tiền đạo ghi 3 bàn cho Hà Nội và 2 cho Hải Phòng. Hà Nội có 3 thắng, 1 hòa, 1 thua trong 5 trận mới nhất | Chưa xác minh lần ra sân và bàn thắng cùng cầu thủ theo đội trong từng cặp | Chưa đo, cần 8/10 trong 120 giây | Chờ |

## T062 và T066 · Quyền nguồn

Lần chạy `local,coverage` từ 12:23:02 đến 12:23:05 UTC. Đã đọc được danh mục
và năm bắt đầu mùa. Mỗi ô bên dưới ghi mã lỗi khi gọi `standings`.
Chỉ báo coverage của danh mục giải không chứng minh quyền truy cập dữ liệu.

| Giải | Mã | 2026/27 | 2025/26 |
|---|---:|---|---|
| Premier League | 39 | PLAN_RESTRICTION | PLAN_RESTRICTION |
| La Liga | 140 | PLAN_RESTRICTION | PLAN_RESTRICTION |
| Serie A | 135 | PLAN_RESTRICTION | PLAN_RESTRICTION |
| Bundesliga | 78 | PLAN_RESTRICTION | PLAN_RESTRICTION |
| Ligue 1 | 61 | PLAN_RESTRICTION | PLAN_RESTRICTION |

Kết quả 0/10. Phản hồi kiểm tra Premier League mùa 2026 nêu phạm vi năm bắt đầu
2022–2024. Với cả 10 cặp, quá trình dừng trước khi kiểm tra lịch, kết quả, diễn
biến, số cú sút, trang cuối danh sách cầu thủ và số liệu từng cầu thủ. Các mục
này chưa được kiểm tra quyền. Báo cáo cục bộ `backend/target/coverage-report.json`
được ghi lại mỗi lần chạy.

Chưa chạy `real`. Khi T062 đạt 10/10, thực hiện [quy trình T066](quickstart.md#4-nghiệm-thu-đầu-cuối).
Ghi từng cặp kèm mã trận, hai mã đội, thời điểm UTC, tỷ số, số sự kiện, sút và
sút trúng đích từng đội, mốc công bố bảng, thứ tự và điểm, mã cầu thủ và đội,
số lần ra sân, bàn thắng, `Match.minute`, kết quả đối chiếu trước và sau mô phỏng
và sai lệch còn lại sau đồng bộ.

## T067 · Phiếu đo 10 người

Chưa thu thập kết quả. Dấu — là chưa đo. Chỉ ghi mã ẩn danh. Dùng cùng bản
demo, múi giờ Asia/Ho_Chi_Minh, [lịch 28/12/2026](http://localhost:3000/?date=2026-12-28).
Cho mỗi người bắt đầu lại từ lịch ở từng lượt. Tính từ lúc mở lịch đến câu trả lời
cuối. Ghi số giây, đúng hoặc sai, có trợ giúp hay không. Không đưa phần đáp án
trong bảng SC cho người thử.

1. SC-001 — Tìm giờ thi đấu của trận sắp đá giữa Hải Phòng và Hà Nội. Đáp án 23:50, yêu cầu không trợ giúp.
2. SC-004 — Mở trận đã kết thúc của Hà Nội và Hải Phòng. Đội nào sút trúng đích nhiều hơn? Đọc số thẻ đỏ và cho biết có xác định được tỷ lệ kiểm soát bóng không.
3. SC-006 — Tìm tiền đạo Minh Quân từng chơi cho Hà Nội và Hải Phòng. Đọc số bàn cho từng đội và số trận Hà Nội thắng trong năm trận gần nhất.

| Người | SC-001 | SC-004 | SC-006 |
|---|---|---|---|
| P01 | — | — | — |
| P02 | — | — | — |
| P03 | — | — | — |
| P04 | — | — | — |
| P05 | — | — | — |
| P06 | — | — | — |
| P07 | — | — | — |
| P08 | — | — | — |
| P09 | — | — | — |
| P10 | — | — | — |
| Số người đạt trong hạn | — | — | — |

## T063–T065 · Bằng chứng kỹ thuật

| Kiểm tra | Kết quả |
|---|---|
| Maven verify, JDK 21 | 35/35 đơn vị, 10/10 tích hợp, không bỏ qua ca nào |
| Vitest | 11/11 |
| Next.js 16.5.3 | Build thành công trong repo và sau npm ci ở thư mục sạch với Node 24.24.0 |
| Playwright Chromium, một worker | 28/28, gồm 3 ca bàn phím và màn hình 320 px trong accessibility.spec.js |
| PostgreSQL 19.0 | Compose trả 190000 và football_demo. Testcontainers chạy Flyway trên DB trống và khởi động lại. Backend demo cũng khởi động lại trên volume hiện có |

Tổng 84/84. Độ trễ từ lúc Playwright nhận phản hồi đến khi kiểm tra được nội dung
đúng trong Chromium cục bộ, theo `frontend/test-results/simulation-*-latency/latency.json`.

| Màn hình | Lượt đầu | Chạy lại |
|---|---|---|
| Danh sách | 20/20, tối đa 25 ms | 20/20, tối đa 17 ms |
| Chi tiết | 20/20, tối đa 16 ms | 20/20, tối đa 17 ms |

Lần chạy này dùng `TESTCONTAINERS_RYUK_DISABLED=true` và
`TESTCONTAINERS_CHECKS_DISABLE=true` trong tiến trình Maven. Flyway cảnh báo
phiên bản PostgreSQL mới nhất đã kiểm chứng là 18. Kiểm tra trình đọc màn hình
chỉ xác minh vùng ARIA, tên đội và nội dung tỷ số trong DOM. Chưa nghe thử bằng
phần mềm đọc màn hình.

## Đối chiếu constitution

| Nguyên tắc | Bằng chứng và giới hạn |
|---|---|
| I. Định danh và nguồn | RecoveryIT tách nhà cung cấp với demo. MatchDetailIT kiểm tra thay đội. Chưa có đối chiếu thật. |
| II. Trạng thái mới nhất | Hai màn hình giữ đúng bản khi trùng, sai thứ tự, hủy bàn và kết nối lại. Đạt mốc độ trễ trên máy thử. |
| III. Kiểm chứng số liệu | Phân biệt 0 và thiếu, kiểm tra luân lưu, trừ điểm, chuyển đội, phong độ 0, 3 và 6 trận. Còn thiếu 10 cặp thật. |
| IV. Giữ ngữ cảnh | Playwright kiểm tra ngày, bộ lọc, bảng, truy vấn, vị trí cuộn, tiêu điểm và bàn phím. Chưa có kết quả 10 người. |
| V. Tình huống bất thường | RecoveryIT dùng nguồn giả lập cho mất kết nối giữa trang, khôi phục, lỗi 401/403/429, hạn mức, lỗi gói, tiếp quản lần nhập hết hạn và kiểm tra khóa thử không có trong đầu ra. |
