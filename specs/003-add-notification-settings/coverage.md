# T002 — Độ phủ nguồn, 31/12/2026

Đối chiếu mẫu cục bộ, không tạo tin từ việc đọc mô phỏng hoặc nạp kho lịch sử. “Có trạng thái” chưa chứng minh chuyển trạng thái theo thời gian.

| Mã | Demo | Free | Real (Highlightly) |
|---|---|---|---|
| REMINDER_15 | Trận 2 có giờ, trận 3 thiếu giờ | Lịch sử, không nhắc | Chỉ hẹn nếu có giờ tương lai xác nhận |
| START | Cần hai phiên bản | Kho đã kết thúc | Có ánh xạ First half |
| SCORE | Trận 1 có tỷ số | Có tỷ số cuối | Có trường current |
| RED_CARD | Không có trong timeline trận 1 | 1035037 có Red Card | Có ánh xạ thẻ đỏ và vàng thứ hai |
| PENALTY_AWARDED | Chưa có | 1223598 và 1223975 có VAR Penalty confirmed | Chưa có bằng chứng quyết định riêng |
| POSTPONED | Trận 3 | Chưa xác minh thay đổi | Có ánh xạ Postponed |
| CANCELLED | Trận 8 | Chưa xác minh thay đổi | Có ánh xạ Cancelled |
| RESCHEDULED | Cần hai giờ xác nhận | Không có chuỗi phiên bản | Phải so hai lần xuất bản |
| FINISHED | Trận 1 | 380 FT ở fixtures-135-2024 | Có ánh xạ Finished |
| CORRECTION | Bàn phút 67 bị rút | 1223598 có VAR Penalty cancelled | Chưa xác minh thu hồi theo ID |

Nguồn đối chiếu gồm backend/src/main/resources/demo/fixtures.sql và details.sql, .football-free/events-*.json, FixtureImporter và MatchDetailImporter. T028 tách VAR Penalty confirmed và Penalty cancelled trong kho Free. Nạp kho không phát tin. Không dùng Goal Penalty hoặc Missed Penalty thay quyết định. Báo cáo cục bộ backend/target/reports/discovery-dec31/probe-report.json ghi 14 diễn biến cho trận 1325434135, không đủ xác minh từng loại. Real chưa đạt SC-007. Không suy thời gian nhận từ phút trận đấu. Chưa có cặp thời điểm phát sinh và nhận để đo sai lệch. So sánh theo UTC, hiển thị giờ Việt Nam, đánh dấu trễ theo FR-007.

## T064 — Đối chiếu ngày 01/01/2027

Docker Desktop 29.6.1, PostgreSQL 19, hai dự án Compose dùng volume riêng. Không sửa kho dùng chung. Kiểm tra cấu hình bằng scripts/test-compose-auth.ps1 cho cả ba chế độ. Mailpit chỉ nhận thư thử cục bộ. Bản sao account.spec.js cho Free và Real thay cổng ứng dụng thành 13003 và Mailpit thành 18025.

| Chế độ | Hồi quy 001 | Hồi quy 002 và phân quyền |
|---|---|---|
| Demo | Kiểm tra các tuyến công khai, lịch, mô phỏng, chi tiết, bảng xếp hạng, hồ sơ và tìm kiếm qua Playwright | Đăng ký, đăng nhập, khôi phục, hai thiết bị, lựa chọn, chuyển phiên và thu hồi từ xa |
| Free | API giải và lịch 25/05/2025 trả 200. Đối chiếu lại 380 trận FT giải 135 mùa 2024, thẻ đỏ 1035037, VAR xác nhận 1223598 và 1223975, hủy 1223598 | Hai ca tài khoản qua Mailpit đạt. Khách gọi favorites, notifications và auth/session đều nhận 401 |
| Real cô lập | Health UP, tắt nhập và bỏ bí mật nguồn. Giải và lịch trả 503 trên cơ sở chưa có phiên bản đã xác nhận. Chưa xác minh đường thành công trên dữ liệu trực tiếp | Hai ca tài khoản qua Mailpit đạt. Ba tuyến riêng trả 401 cho khách như Free |

Đã thực thi roles.sql bằng psql với ON_ERROR_STOP trong giao dịch riêng trên public và free_archive của cơ sở thử. Compose Demo mặc định tắt đẩy. Với profile push và cặp VAPID thử riêng, web, frontend, db và Mailpit healthy, sender khởi động. Không cấp khóa riêng VAPID cho web. Cấu hình sender của compose.yaml trỏ tới football_demo. Không dùng nguyên cấu hình này cho Free hoặc Real.

Các kiểm tra trên không chứng minh độ phủ Real của SC-007. Chưa có mẫu mới để đổi kết luận T002. Không dùng hạn mức nhà cung cấp cho đợt thử này.

RoleMigrationIT đạt 2/2 trên bản sao PostgreSQL, RequestPolicyIT đạt 3/3. NotificationMigrationTest và migration mới đến V22 đã chạy. Kiểm tra phân biệt quyền ghi dữ liệu bóng đá của import, quyền xử lý delivery của sender và quyền web. Không dùng kết quả này thay việc cấu hình đúng danh tính từng tiến trình khi triển khai.


## T072 — Đối chiếu lại ngày 01/01/2027

Đã rà soát các báo cáo Highlightly lưu sẵn trong backend/target/reports, gồm các báo cáo coverage và hai probe-report.json. Chúng cho biết phạm vi giải, mùa, hồ sơ và chỉ số tổng hợp. Chưa có chuỗi phiên bản được phép dùng kèm kết quả nhận trên thiết bị cho từng mã. Không gọi API nhà cung cấp hoặc tiêu hao hạn mức. Không dùng kho Free để nghiệm thu Highlightly.

| Mã | Chrome với Demo, bật / tắt | Real bật | Real tắt |
|---|---|---|---|
| REMINDER_15 | 1 / 0 | Chưa đạt | Chưa đạt |
| START | 1 / 0 | Chưa đạt | Chưa đạt |
| SCORE | 1 / 0 | Chưa đạt | Chưa đạt |
| RED_CARD | 1 / 0 | Chưa đạt | Chưa đạt |
| PENALTY_AWARDED | 1 / 0 | Chưa đạt | Chưa đạt |
| POSTPONED | 1 / 0 | Chưa đạt | Chưa đạt |
| CANCELLED | 1 / 0 | Chưa đạt | Chưa đạt |
| RESCHEDULED | 1 / 0 | Chưa đạt | Chưa đạt |
| FINISHED | 1 / 0 | Chưa đạt | Chưa đạt |
| CORRECTION | 1 / 0 | Chưa đạt | Chưa đạt |

Mỗi ô Demo đếm theo sự kiện, kiểm tra tag khi bật và không có lượt mới khi tắt. [Validation](validation.md) ghi thời gian quan sát, cách thử và giới hạn. Không có bằng chứng mới cho PENALTY_AWARDED trên Real. Giữ UNVERIFIED và không suy quyết định từ kết quả đá phạt. Bảng T002 ở trên vẫn là căn cứ phân biệt trạng thái có trường dữ liệu và thay đổi đã xác nhận.

## T076 · 01/01/2027

Đối chiếu 18 trận Highlightly trong hai lượt truy vấn chỉ đọc. Mỗi trận có một phiên bản. Bốn trận có Red Card, hai trận có Penalty. Không trận nào có quyết định VAR trao hoặc hủy phạt đền. [Danh mục sự kiện Highlightly](https://highlightly.net/football-api/documentation/events/) xác định VAR Penalty và VAR Penalty Cancelled riêng với Penalty và Missed Penalty. Bộ nhập hỗ trợ hai quyết định theo hợp đồng. EventKind vẫn ghi UNVERIFIED cho nguồn Real đến khi có mẫu quan sát được.

| Sự kiện | Real bật | Real tắt | Dữ liệu còn thiếu |
|---|---|---|---|
| REMINDER_15 | Chưa đạt | Chưa đạt | Lịch tương lai và lần chốt trước 15 phút |
| START | Chưa đạt | Chưa đạt | Chuyển từ chờ sang đang đấu |
| SCORE | Chưa đạt | Chưa đạt | Tỷ số trước và sau thay đổi |
| RED_CARD | Chưa đạt | Chưa đạt | Thẻ mới so với phiên bản trước |
| PENALTY_AWARDED | Chưa đạt | Chưa đạt | Quyết định trao và phiên bản thu hồi độc lập với cú đá |
| POSTPONED | Chưa đạt | Chưa đạt | Chuyển sang hoãn |
| CANCELLED | Chưa đạt | Chưa đạt | Chuyển sang hủy trận |
| RESCHEDULED | Chưa đạt | Chưa đạt | Hai giờ đấu đã xác nhận |
| FINISHED | Chưa đạt | Chưa đạt | Chuyển sang kết thúc |
| CORRECTION | Chưa đạt | Chưa đạt | Sự kiện đã phát và phiên bản sửa hoặc thu hồi |

Cả 20 ô còn thiếu đối chiếu hộp tin và thiết bị thật sau nhập nguồn. [Nhật ký T076](validation.md) phân biệt kiểm thử tích hợp với dữ liệu quan sát.
