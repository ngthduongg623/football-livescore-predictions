# Kiểm chứng nền tảng 003

## T001 — Trước thay đổi, 31/12/2026

Docker không có container đang chạy tại thời điểm kiểm kê. Demo có bộ mẫu 28/12/2026, Free có kho cục bộ .football-free, Real có báo cáo kiểm tra lưu trên máy. Không thay đổi cơ sở dữ liệu đang dùng hoặc gọi nguồn ngoài.

JDK 21, từ backend chạy `.\mvnw.cmd test` đạt 70/70. Chạy `.\mvnw.cmd "-Dtest=FavoritesContractIT,SelectionContractIT,RequestPolicyIT,RoleMigrationIT" test` đạt 5/5 trên Testcontainers PostgreSQL 19, gồm nâng cấp hai schema và hợp đồng 002. Phạm vi này chưa đo E2E trên ba môi trường thật.

## Kiểm tra nền tảng trên workspace ngày 31/12/2026

Kết quả T001 ở trên là ghi chép có sẵn trước lần rà soát. Lần này giữ nguyên các thay đổi đang có trong workspace. Docker Desktop được khởi động để chạy PostgreSQL 19 bằng Testcontainers. Không áp dụng DDL vào cơ sở đang sử dụng.

- T002 và T011 — Đối chiếu [độ phủ](coverage.md) với 10 mã EventKind. Real chưa có bằng chứng cho quyết định phạt đền riêng. Không suy ra quyết định từ kết quả cú sút.
- T004–T009 — NotificationMigrationTest kiểm tra mốc V16 chưa có favorite_league, nâng cấp V20, giữ hai tài khoản và lựa chọn cũ. Thử khóa trùng, loại sai, mốc nhắc, hạn tin, thử thách sai thế hệ, thiết bị thiếu đăng ký và ràng buộc một trong hai loại lượt gửi. Kiểm tra rollback bằng ImportPublisher với đồng hồ điều khiển được.
- T010 — Ca nâng cấp từ V16 ban đầu thất bại ở provider_batch do thiếu quyền. Sau khi sửa bootstrap đối tượng V12–V16, RoleMigrationIT qua cả V9 và V16 trên public và free_archive, kiểm tra quyền thực tế bằng ba vai trò.
- T012 — Từ frontend chạy npm.cmd run test:unit đạt 36/36, npm.cmd run build thành công và npm.cmd run test:e2e -- settings-foundation.spec.js --workers=1 đạt 2/2 với dữ liệu phiên giả lập ở 320px. Đây là khung Cài đặt, các công tắc chức năng thuộc giai đoạn sau.
- T013 — Từ backend dùng JDK 21 chạy .\mvnw.cmd "-Dtest=*Test,FavoritesContractIT,SelectionContractIT,RequestPolicyIT,RoleMigrationIT" test. Tổng 80 ca, 79 đạt, 1 ca Web Push trình duyệt chạy tách biệt. RequestPolicyIT đạt 3/3. Các API nghiệp vụ và xác minh quyền sở hữu thiết bị thuộc các task sau, chưa nghiệm thu đầu cuối.

## T003 — Web Push thật

Java 21 với nl.martijndwars:web-push 5.1.2, VAPID và AES128GCM. Lần thử ban đầu đã nhận tin nhưng chưa xác minh danh sách thông báo. Lần chạy xác nhận ngày 31/12/2026 bằng Chrome 159.0.8154.113 có giao diện, hồ sơ tạm và tham số --disable-features=NativeNotifications. Quyền thông báo chỉ được cấp cho trang thử loopback trong hồ sơ này. Dùng phương thức tự động trong [quickstart](quickstart.md).

- SEND 11:42:08.572 giờ Việt Nam. Dịch vụ trả 201.
- DISPLAY 11:42:10.659 sau khi worker kiểm tra nội dung, không còn tab ứng dụng và showNotification hoàn tất.
- VERIFIED 11:42:10.671 sau khi getNotifications tìm đúng thẻ và tiêu đề. Khoảng 2,10 giây từ lúc gửi. Maven 2/2 đạt, trình điều khiển Chrome kết thúc thành công.

Đây là một lần kiểm tra đường truyền thật ở cấp trình duyệt. Chưa kiểm tra người dùng nhìn thấy biểu ngữ Windows, chưa nghiệm thu tỷ lệ SC-004. Phép thử Chrome dùng Node 26.13.0 của máy. Đã chạy lại Vitest (36/36), Next build và Playwright Cài đặt (2/2) bằng Node 24.15.0 trong backend/target/runtime003, đúng dải dự án.

## T014–T037 — Theo dõi yêu thích, 31/12/2026

Đã chạy các mục 1–3 và 4a của [quickstart](quickstart.md) với đẩy tắt. Dùng Docker Compose riêng us1003, PostgreSQL 19, Mailpit, JDK 21 và Node 24.15.0. Không gọi API bên ngoài hoặc thêm đường dẫn điều khiển thử vào ứng dụng.

| Kiểm tra | Bằng chứng và phạm vi |
|---|---|
| SC-001 | priority.spec.js kiểm tra M, X, G, MX, MG, XG, MXG, số nhãn, một dòng mỗi trận và lọc giải. LeagueFavoritesTest kiểm tra hai phiên, hai giải cùng tên, lưu/bỏ lặp, mục mất khả dụng và kết quả theo ngày. Chạy thêm favorites, standings, schedule, match-detail để kiểm tra điều hướng và hồi quy. |
| SC-002 ở máy chủ | EventPublicationTest xuất bản qua ImportPublisher trên PostgreSQL thử. Mốc 0–0, 1–0 lặp, 0–0 cũ, 0–0 đính chính và 18 thay đổi tiếp theo cho đúng 20 tin dù khớp cả ba lý do. Kiểm tra thêm thẻ đỏ, đổi thứ tự, thu hồi, nguồn không hoạt động, kho lịch sử và giao dịch lỗi. |
| SC-002 ở trình duyệt | inbox.spec.js dùng phản hồi API mô phỏng và đồng hồ Playwright. Sau mỗi bước 10.001 ms, 20/20 lần đúng tỷ số ở lịch, chi tiết, tin mới nhất và đúng bộ đếm ở ba trang. Giữ tin và cảnh báo khi trễ hơn 120 giây, xóa cảnh báo sau xác nhận mới. Đây là hai phép thử riêng ở máy chủ và trình duyệt. Chưa đo xuyên suốt từ nhà cung cấp Real đến màn hình. |
| FR-006 và FR-013 | InboxContractTest kiểm tra 25 tin, hai trang 20 + 5, đọc lặp còn 24, tin 26 trước mốc được đọc, tin 27 sau mốc còn lại khi gửi lại cùng mã, phiên khác, phiên bản tùy chọn và dọn sau 720 giờ. Playwright kiểm tra lỗi ghi, cùng mã thử lại, hết hạn khi trang mở và khôi phục tiêu điểm tin ở trang hai. |
| SC-003 phần 4a | 10 vòng A → khách → B qua hai tab Demo với Back, đồng bộ lựa chọn và giữ tùy chọn khi đăng nhập lại. MockMvc kiểm tra 10 vòng với hộp tin A có 25 tin, B trống, khách bị từ chối, CSRF, sai view, ID và con trỏ khác chủ. Kiểm tra riêng xóa tin khi đổi phiên hai tab. Đặt lại mật khẩu từ xa ẩn dữ liệu lịch, đội, chi tiết, yêu thích sau 9.674, 9.707, 9.793 và 29.746 ms, kể cả khi chặn xác minh phiên và chuông trên trang cuối. |
| T029 và T030 | HighlightlySchedulerTest kiểm tra chu kỳ 60 giây. ReminderTest đổi giờ 20:00 sang 21:00, bỏ mốc 19:45, chỉ nhắc một lần ở 20:45 khi hai worker cùng chạy. Thử hoãn, hủy, bỏ theo dõi và khởi động lại. |

Ca ghi tin đồng thời với hai lần đọc tất cả cùng mã phát hiện khóa chéo giữa user_account và account_inbox. Đổi khóa chủ phiên sang FOR NO KEY UPDATE để tương thích với kiểm tra khóa ngoại. Chạy lại 12 ca về đồng thời, phiên, quyền và yêu thích đều đạt. Kiểm tra mốc bằng through_seq thực tế, không giả định bên nào thắng.

Lượt Maven cuối lúc 13:42 ngày 31/12/2026 chạy *Test, SessionIsolationIT, ConcurrentSelectionIT, RequestPolicyIT, FavoritesContractIT, SelectionContractIT và RoleMigrationIT. Trong 88 ca có 87 đạt, 1 ca PushSmokeTest cần bật thử đẩy thật được bỏ qua. Không có lỗi. Vitest chạy lại đạt 36/36. Next.js build và Compose health check đạt. Playwright chạy trên Chromium với một worker. Lượt 30 ca đầu có ba ca dùng phiên giả nhưng thiếu phản hồi giả cho chuông hoặc tùy chọn. Đã bổ sung phản hồi theo viewId và chạy lại cả ba thành công, kể cả màn hình 320px. Hai ca bổ sung kiểm tra hết hạn và quay lại trang hai đều đạt.

### Giới hạn Real

Theo [độ phủ nguồn](coverage.md), chưa xác minh được quyết định phạt đền độc lập trên Highlightly. Không suy từ bàn thắng hay cú sút hỏng. V21 hỗ trợ dữ liệu VAR rõ ràng trong kho Free, nạp kho không tạo tin. Hạn mức nguồn có thể làm trễ lượt lấy dữ liệu, vẫn dự phòng 5 lượt. Chưa nghiệm thu SC-007 trên Real hoặc các phép đo chuyển phát của US2.

## T038–T061 — Web Push, giao diện và phông chữ, 31/12/2026

Môi trường thử độc lập us2003, PostgreSQL 19, JDK 21, Node 24.15.0, Mailpit và Chrome trên Windows. Dùng HTTPS loopback với chứng chỉ thử, cặp VAPID thử riêng và hồ sơ Chrome tạm. Không dùng khóa hay tài khoản thật. Mốc thời gian dưới đây theo giờ Việt Nam.

- Maven chạy *Test và sáu lớp tích hợp về phiên, yêu thích, chính sách yêu cầu, chuyển quyền. 91 đạt, 1 bỏ qua do PushSmokeTest thủ công cần cờ riêng. Chạy lại PushContractTest và DeliveryTest sau khi bổ sung kiểm tra quyền đọc, liên kết, hết hạn và so từng loại, đạt 4/4.
- SC-003 phần 4b. DeliveryTest chạy 10 vòng A → khách → B, xếp tin cho A, chiếm lượt, đăng xuất, gắn B rồi nhận phản hồi gửi muộn. Cả 10 lượt bị hủy. Kiểm tra hai tiến trình nhận việc, 410, Retry-After, 20 sự kiện sau tắt. PushContractTest kiểm tra cookie khác chủ, CSRF, thế hệ, thử thách hết hạn và dùng lại, bind, đọc đúng phiên rồi thu hồi toàn bộ phiên. Kiểm thử trình duyệt dùng worker sau khi đóng tab với phản hồi giả, hai bản lặp hiển thị một lần và từ chối khi trả 404. Chuỗi đổi phiên có hàng đợi được kiểm tra ở tầng máy chủ, chưa đo 10 vòng A → khách → B với hai tab và dịch vụ thật cùng lúc.
- FR-009. DigestScheduler dùng giờ Việt Nam, khoảng mở đầu và đóng cuối. Ca tích hợp kiểm tra 10 trận kết thúc, hai lần đính chính, một trận thiếu tỷ số, đổi giờ cùng ngày và kỳ tiếp theo trống. Không phát tin từ việc nhập lại kho.
- SC-006. Next.js build thành công, Vitest 36/36, Playwright 20/20 ở nhóm accessibility, inbox, priority, push, settings-foundation, theme và vietnamese-fonts. CDP kiểm tra phông thực dùng cho 16 mẫu mỗi lượt gồm 400/600/700/900, đứng/nghiêng, NFC/NFD cả hoa và thường. Chromium dùng đúng Be Vietnam Pro và chỉ dùng Noto Sans khi chặn phông chính. Chụp tám ảnh ở 320 và 1280 px cho hai chế độ và hai họ phông. Kiểm tra tương phản chữ của Cài đặt từ 4,5:1, điều hướng bằng phím, lỗi ghi bộ nhớ và quay lại lịch giữ ngày cùng bộ lọc. Tệp, SHA-256, nguồn và giấy phép OFL ở frontend/public/fonts.

### SC-007 — Dữ liệu kiểm thử

Mỗi ô ghi số tin hộp tin / số lượt đủ điều kiện gửi. DeliveryTest kiểm tra trực tiếp từng mã với PostgreSQL, không coi số lượt xếp hàng là số lần Chrome hiển thị. Đo hiển thị tách riêng tại SC-004.

| Mã | Bật | Tắt |
|---|---|---|
| REMINDER_15 | 1 / 1 | 0 / 0 |
| START | 1 / 1 | 0 / 0 |
| SCORE | 1 / 1 | 0 / 0 |
| RED_CARD | 1 / 1 | 0 / 0 |
| PENALTY_AWARDED | 1 / 1 | 0 / 0 |
| POSTPONED | 1 / 1 | 0 / 0 |
| CANCELLED | 1 / 1 | 0 / 0 |
| RESCHEDULED | 1 / 1 | 0 / 0 |
| FINISHED | 1 / 1 | 0 / 0 |
| CORRECTION | 1 / 1 | 0 / 0 |

### SC-007 — Nguồn Real

| Mã | Bật | Tắt |
|---|---|---|
| REMINDER_15 | Chưa đạt | Chưa đạt |
| START | Chưa đạt | Chưa đạt |
| SCORE | Chưa đạt | Chưa đạt |
| RED_CARD | Chưa đạt | Chưa đạt |
| PENALTY_AWARDED | Chưa đạt | Chưa đạt |
| POSTPONED | Chưa đạt | Chưa đạt |
| CANCELLED | Chưa đạt | Chưa đạt |
| RESCHEDULED | Chưa đạt | Chưa đạt |
| FINISHED | Chưa đạt | Chưa đạt |
| CORRECTION | Chưa đạt | Chưa đạt |

Chưa có chuỗi thay đổi Highlightly thật và thiết bị nhận tương ứng cho đủ 20 trường hợp. Riêng PENALTY_AWARDED chưa có bằng chứng nguồn độc lập. Đối chiếu [độ phủ](coverage.md).

### SC-004 — Kiểm tra truyền thật trên Chrome

Chi tiết [40 lượt bật](sc004.csv) ghi giờ chốt hoặc giờ tạo lượt theo giờ Việt Nam. Ba cột cuối là mili giây từ mốc đến lúc ghi hàng đợi, lưu trạng thái được dịch vụ đẩy chấp nhận và kiểm tra thấy thông báo bằng getNotifications theo đúng mã. Số liệu đã bỏ mã thiết bị, mã chuyển phát và nội dung. Thời gian quan sát là cận trên của thời gian hiển thị tại trình duyệt. Không đo việc người dùng nhìn thấy biểu ngữ Windows.

| Nhóm | Quan sát trong 60 giây | Xếp hàng lâu nhất | Chấp nhận lâu nhất | Quan sát muộn nhất |
|---|---|---|---|---|
| Thành viên, một hồ sơ, tab ứng dụng đã đóng | 20/20 | 16 ms | 702 ms | 1.260 ms |
| Khách, 20 hồ sơ độc lập, chốt 20:37 | 20/20 | 2.709 ms | 4.435 ms | 16.674 ms |
| Thiết bị đã tắt | 0/20 | Không xếp lượt | Không gửi | Không hiện |

Thành viên đăng ký và xác minh qua Mailpit, đăng nhập, kiểm tra liên kết, đóng tab rồi đưa 20 sự kiện mẫu vào cơ sở thử. Phép đo này dùng dữ liệu đã xếp hàng trực tiếp trong giao dịch thử, không bao gồm thời gian nhà cung cấp hoặc quá trình nhập lịch. Ca tắt xác nhận enabled=false, kiểm tra 20 lần tạo sự kiện và quan sát đủ 60 giây. DeliveryTest kiểm tra đường InboxWriter độc lập. Khách dùng giờ Việt Nam và kết quả mẫu, chốt qua DigestScheduler thật. Worker và tiến trình sender chạy với đăng ký Chrome, dịch vụ Web Push thật và HTTPS loopback.

Các lượt thăm dò không ổn định khi gắn trình kiểm tra trực tiếp vào worker. Ở 20:24 chưa ghi nhận được lần hiển thị nào. Ở 20:30 chỉ có 17 hồ sơ xác nhận trước mốc và ghi nhận được 16 lượt. Ở 20:34 có 20 lượt được dịch vụ chấp nhận nhưng chỉ ghi nhận 5/20 lần hiển thị. Chưa xác định nguyên nhân. Lần đo độc lập lúc 20:37 không gắn mã theo dõi vào worker. Đã đóng cả 20 tab ứng dụng trước mốc, ghi 20 yêu cầu lấy nội dung, sau 15 giây mở trang kiểm tra trống cùng nguồn và đối chiếu đủ 20 mã thông báo thật. Kết quả không bảo đảm tỷ lệ trên mọi trình duyệt hay mạng.

Sau khi dựng ảnh thử, đã điều chỉnh ưu tiên HTTP, phiên bản đăng ký chờ, mốc khách, liên kết lại và khôi phục giờ nếu lỗi. Các lần chạy cuối ở mã nguồn gồm 20/20 Playwright và bộ Maven chọn lọc về thiết bị, gửi tin, phiên, chính sách yêu cầu. Chưa đo lại toàn bộ 40 lượt trên ảnh dựng mới.

## T062–T066 — Nghiệm thu ngày 01/01/2027, giờ Việt Nam

### Tải và phục hồi

Windows, Docker Desktop 29.6.1 cấp 16 CPU và 31.2 GiB RAM, PostgreSQL 19.0 Testcontainers, JDK 21.0.9. NotificationLoadTest ghi 1.000 tài khoản cùng theo giải 1, mỗi tài khoản một thiết bị, 20 sự kiện SCORE cách nhau 10 giây. Tính từ trước giao dịch đến sau commit rồi đến cuối lần xử lý lô cuối, gồm cả thao tác ghi kết quả. Dùng đường claim, xác minh lại và complete của PushWorker với bộ nhận giả trả 201. Mỗi đợt đợi 500 ms giữa các lô. Không đo mã hóa hay mạng.

| Lần chạy | Vào hàng đợi lâu nhất | Bàn giao xong lâu nhất | Kết quả |
|---|---:|---:|---|
| Thử 128 lượt/lô | 752,084 ms | 8,045 giây | 20.000 tin và 20.000 mã bàn giao duy nhất |
| Kiểm tra lại khi chạy đồng thời các bộ khác | 1.363,964 ms | 24,499 giây | 100% trong 5 giây, mọi lượt trước giây 40 |

Giữ lô 128 vì đã đạt cả hai ngưỡng và có thể xử lý 1.000 thiết bị trong tám lô khi bộ nhận sẵn sàng. Không suy ra công suất tối đa hay cam kết độ trễ ngoài thử nghiệm. Lượt kiểm tra trung gian đếm lại delivery cuối bài chỉ thấy 8.000 hàng vì job tự xóa sau hạn. Đã chuyển sang đối chiếu 1.000 cặp thiết bị và sự kiện ACCEPTED ngay sau từng đợt, đồng thời kiểm tra tổng 20.000 lần gọi, mã duy nhất và tin còn trong hộp.

Phát lại sự kiện 20 và xuất bản đồng thời 21, 22 cho đủ 1.000 dãy seq liên tục 1–22. Giả lập dừng gửi và đặt 2.000 lượt chờ quá hạn. Khi bật lại không nhận lượt cũ nào, nhận đủ 1.000 lượt mới. Tại mốc 720 giờ xóa đủ 23.000 tin, không còn delivery, giữ 23 sự kiện. Đây là phép thử dịch thời gian trong cơ sở cô lập. Xem quy trình vận hành trong [quickstart](quickstart.md).

### Hồi quy và tiêu chí

- Maven test đạt 83/83 ca tự động, một ca cần bật riêng. Lượt tích hợp *IT và NotificationMigrationTest đạt 47/47. Ca riêng PushSmokeTest với push.smoke và push.verifyDisplay dùng hồ sơ Chrome tạm, SEND 13:50:04.356 và VERIFIED 13:50:12.279 khi đã đóng tab.
- Dùng Node 24.15.0 cho script. npm.cmd ci cài được nhưng trình khởi chạy npm hệ thống báo Node 26.13.0. Chạy npm-cli.js qua Node 24 cho Vitest 36/36, Next build và Playwright. Đã cài Chromium 1260. Lần đầu đạt 66/68. Kiểm tra Back ban đầu đặt dòng sát cuối, chiều cao trang thay đổi 799 xuống 798 px làm mất 1 px cuộn. Đặt điểm đo còn chỗ cuộn và giữ nguyên sai số. React có thể thay vùng main chứa mẫu chữ, nên chờ nút Sáng rồi đặt mẫu độc lập. Bổ sung đủ phụ âm, khoảng cách và câu mẫu. Cả bốn ca vị trí và hai ca phông đạt 18/18 khi lặp ba lần. Không tính là một lượt 68/68 liên tục.
- [Đối chiếu nguồn, quyền và triển khai](coverage.md) ghi rõ giới hạn của bản Real cô lập.

| Mã | Kết quả và giới hạn |
|---|---|
| SC-001 | Đạt 7/7 tổ hợp M, X, G trên lịch thử. |
| SC-002 | Đạt 20/20 trên hai phép kiểm máy chủ và trình duyệt riêng như mô tả ở T014–T037. Chưa đo liền mạch từ nguồn Real. |
| SC-003 | Đạt theo hai phần độc lập. 10 vòng hai tab và 10 vòng xử lý lượt chờ ở backend. Sau đặt lại mật khẩu, bốn màn hình ẩn dữ liệu sau 7.770, 8.031, 8.741 và 28.492 ms. |
| SC-004 | Xem phép đo Chrome bên dưới. |
| SC-005 | Người tổ chức xác nhận nhóm 5 khách và 5 thành viên đạt ít nhất 9/10. Tự đổi giao diện, bật rồi tắt đẩy và nêu đúng trạng thái cuối trong 60 giây, không trợ giúp. Chưa có số chi tiết từng người hoặc thời gian riêng. |
| SC-006 | Đạt kiểm tra phông tự động trên Chromium với hai chế độ, NFC và NFD, 4 độ đậm, đứng và nghiêng, phông chính và dự phòng. Phép đo CDP dùng mẫu trên Cài đặt. Chưa thay thế kiểm tra trực quan từng dấu trên cả ba trang. |
| SC-007 | 20/20 ở mức hộp tin và điều kiện xếp lượt trên mẫu. Chưa có chứng cứ hiển thị thiết bị từng loại. Real chưa đạt, giữ nguyên bảng từng loại bên trên. |

### SC-004 trên bản dựng mới

Thử trên Chrome với hồ sơ tạm, localhost là ngữ cảnh an toàn cục bộ, VAPID thử và dịch vụ đẩy thật. Dùng truy vấn getNotifications sau khi đóng tab, không lấy mã HTTP thay hiển thị. Thành viên đã liên kết, dữ liệu Demo tạo ngay ở bước xếp lượt. Ghi nhận 19/20 mã hiển thị trong cửa sổ quan sát, đạt ngưỡng 19. Lượt cuối chưa xác minh. Thiết bị tắt được xác nhận ở cơ sở thử, 20 lần tạo tin không xếp lượt, 0/20 hiển thị. Không suy ra mốc hiển thị chính xác của hệ điều hành.

Đợt khách 14:00 có 19 hồ sơ xác nhận đăng ký, một hồ sơ không xác nhận. Lấy mẫu khoảng 19 giây sau mốc thấy 15/19, đóng hồ sơ trước hạn 60 giây nên không dùng đợt này để kết luận. Hồ sơ kiểm tra đơn lúc 14:01 nhận tin. Đợt 14:03 có một lần không xác nhận đăng ký và dùng thêm một hồ sơ khác trước mốc chốt. Đủ 20 hồ sơ đã bật, đóng tab trước giờ gửi. PostgreSQL ghi 20 ACCEPTED. Truy vấn thông báo qua trang kiểm tra cùng nguồn từ giây 15 ghi nhận 20/20 trong khoảng 20.052–22.223 ms sau giờ chốt. Đây là cận trên khi quan sát, không phải thời gian xuất hiện chính xác. Bộ nhận khách đếm theo từng hồ sơ, không dùng biến tổng theo dõi riêng cho thành viên.

Kết quả đạt ngưỡng đếm của SC-004 trên máy thử. Không có đủ cặp thời gian vào hàng đợi và chấp nhận từng lượt cho lần đo mới. File sc004.csv thuộc đợt 31/12. Đợt này không thay thế thử trên HTTPS công khai hoặc bằng chứng Real theo loại.


## T067–T075 — Kiểm tra lại ngày 01/01/2027

### SC-007 trên thiết bị với dữ liệu Demo

Dùng dự án Docker qa075 với PostgreSQL 19 riêng, Mailpit, Chrome tạm đã cấp quyền và VAPID thử. Hồ sơ xác nhận trạng thái đã liên kết trước phép đo. Chạy từng mã bằng dữ liệu mẫu qua SQL lấy từ InboxWriter trên cơ sở thử, dùng sender và service worker thật. Kiểm tra tag tương ứng bằng getNotifications sau từng lần bật. Sau đó tắt loại qua PUT preferences, tạo sự kiện mới, bật lại và kiểm tra không có lượt mới hoặc tin bù. Đối chiếu số tin còn lại của từng loại. DeliveryTest.receiverMatrix kiểm tra riêng đường Java qua PushWorker và bộ nhận giả, gồm số lần nhận ở cả hai trạng thái.

| Loại | Bật, hộp tin / đẩy quan sát | Tắt, hộp tin / lượt gửi mới | Cận trên quan sát khi bật (ms) |
|---|---|---|---:|
| REMINDER_15 | 1 / 1 | 0 / 0 | 4489 |
| START | 1 / 1 | 0 / 0 | 1502 |
| SCORE | 1 / 1 | 0 / 0 | 1248 |
| RED_CARD | 1 / 1 | 0 / 0 | 1248 |
| PENALTY_AWARDED | 1 / 1 | 0 / 0 | 986 |
| POSTPONED | 1 / 1 | 0 / 0 | 958 |
| CANCELLED | 1 / 1 | 0 / 0 | 2000 |
| RESCHEDULED | 1 / 1 | 0 / 0 | 2152 |
| FINISHED | 1 / 1 | 0 / 0 | 798 |
| CORRECTION | 1 / 1 | 0 / 0 | 860 |

Kết quả mẫu đạt 20/20. Thời gian tính từ trước khi tạo sự kiện đến lần đầu thấy đúng tag. Riêng lời nhắc đo lại với trận 2 từ kickoff_at trừ 15 phút, cố ý trì hoãn xếp lượt ít nhất 1,7 giây. Cuối lượt thử 10 loại, Chrome chỉ còn hiển thị đồng thời hai thông báo. Con số trong bảng dựa trên quan sát tại từng bước. Không suy từ số thông báo còn giữ hoặc từ HTTP 201. Đây là phép thử có tab mở. Phép thử đóng tab thuộc SC-004.

Bảng SC-007 Real bên trên vẫn ghi **Chưa đạt** cả hai trạng thái của từng loại. [Đối chiếu nguồn](coverage.md) chưa có chuỗi bằng chứng hợp lệ để xác nhận Real. Không có thay đổi ánh xạ cú đá phạt đền.

### Hồi quy

- T067–T068 kiểm tra giờ xác nhận của lịch và chi tiết theo giải theo dõi. Chi tiết trận 1 trễ 121 giây phải cảnh báo dù trận 4 mới. Khi chỉ trận 4 trễ, cảnh báo phụ thuộc việc theo dõi giải 2. Xác nhận mới xóa cảnh báo. Bản 1–0 chờ thử lại không được lấy sau đính chính 0–0. Giữ hai tin lịch sử.
- T069 kiểm tra khi mục hết hạn nằm ngoài trang. Nếu không đếm được chính xác, chuông tạm ẩn số và đồng bộ lại khi có mạng. Không gọi lặp 100 ms. Khi nhận sự kiện offline, cơ chế bảo vệ phiên vẫn ẩn dữ liệu riêng.
- T070–T071 kiểm tra tắt và bật lại trước claim, sau claim và khi đang thử lại. Cả ba lượt bị hủy. Tin khác loại và lịch sử còn nguyên. Mốc giao việc và lấy nội dung lần lượt giới hạn ở 40 và 60 giây tính từ giờ nhắc.
- T073 tìm kiếm với 21 kết quả. Tài khoản A thấy giải cuối lên đầu, trang sau còn đúng một dòng. B và khách giữ thứ tự công khai. Kiểm tra lại qua hai tài khoản ở máy chủ và đổi phiên ngay trên trang hai ở trình duyệt.
- T074 kiểm tra 12 trận, loại 1 hoãn và 1 đang đá. Trong 10 trận còn lại có 1 thiếu tỷ số và 1 sửa hai lần. Kiểm tra đầu khoảng mở, cuối khoảng đóng, nguồn thiếu, ngày trống vẫn lưu mốc, trạng thái sau đăng xuất 06:30 chỉ tính kết quả 06:40, bỏ 06:20. Đổi giờ 07:00 sang 08:00 cùng ngày không tạo lượt thứ hai.
- T075 dùng Chromium với phiên thử trên lịch, Thông báo và Cài đặt. Đối chiếu phông thực bằng CDP và 48 ảnh câu mẫu gồm 3 trang × 2 phông × 2 giao diện × 2 chiều rộng (320 và 1280 px) × 2 dạng Unicode. So sánh điểm ảnh giải mã trên nền màu surface của từng giao diện. Cả 24 cặp NFC/NFD trùng khớp. Xem trực tiếp từng cặp qua ảnh đại diện, không thấy cắt dấu, chồng dấu hay ô vuông. Be Vietnam Pro hoạt động mặc định và Noto Sans khi chặn phông chính. Bộ chữ riêng trên Cài đặt kiểm tra thêm 400/600/700/900, đứng và nghiêng.

Lượt Maven chọn lọc kết thúc 14:23 giờ Việt Nam đạt 27/27 trên 16 lớp, gồm NotificationRegressionTest, DeliveryTest, PushContractTest, PrioritySearchTest, các ca hợp đồng và phân quyền. Next build thành công. Vitest đạt 36/36. Playwright đạt 20/20 trên Docker với inbox, priority, profiles và vietnamese-fonts. Không chạy lại phép thử tải T063 hoặc toàn bộ các bộ cũ trong lượt này.

## T076 · Đối chiếu Highlightly ngày 01/01/2027

Hai lượt HighlightlyNotificationProbeIT chạy trên PostgreSQL 19 cô lập. Mỗi lượt giới hạn 10 truy vấn kể cả thử lại, giữ dự phòng 5. Khóa lấy từ môi trường trong tiến trình. Không bật đồng bộ hệ thống đang phục vụ.

- 18 giờ 54–55 giờ Việt Nam, dùng danh sách discovery-dec31/probe-report.json. Mã trận 1325434135, 1173824230, 1336471605, 1183908580, 1319235451, 1172882173, 1340513004, 1181709596, 1321427627, 1181191337. Hạn mức còn 90.
- 18 giờ 59, hai truy vấn lịch Premier League với `-Dhighlightly.dates=2025-10-03,2025-10-18` và tám chi tiết 1173556165, 1173565526, 1173568930, 1173567228, 1173564675, 1173563824, 1173562973, 1173568079. Hạn mức còn 80.
- Red Card xuất hiện ở 1173824230, 1319235451, 1340513004 và 1173568079. Penalty ở 1340513004 và 1173564675 chỉ là bàn thắng. VAR Goal Cancelled ở 1336471605 là hủy bàn. Không có VAR Penalty hoặc VAR Penalty Cancelled theo [hợp đồng Highlightly](https://highlightly.net/football-api/documentation/events/).
- Bản sao diễn tập Real không có trận hay lịch sử nhập. Một ảnh chụp mỗi trận không chứng minh thay đổi. Không tạo thông báo từ lần nhập lịch sử.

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

Chưa xác nhận trường hợp nào trên cả hai kênh Real. Không có sự kiện đầu vào đủ điều kiện thì việc thiết bị im lặng cũng không chứng minh tùy chọn tắt hoạt động.

### Kiểm thử hợp đồng

HighlightlyPenaltyIT thay loại sự kiện trên mẫu cục bộ theo thứ tự Penalty, Missed Penalty, VAR Penalty, lặp VAR Penalty, VAR Penalty Cancelled. Trước sửa, bộ nhập báo UNKNOWN_EVENT. Sau sửa, hai cú đá không tạo quyết định. Tài khoản bật nhận một PENALTY_AWARDED rồi một CORRECTION trong hộp tin và hai lượt ở đầu nhận mô phỏng qua PushWorker. Tài khoản tắt nhận 0 ở mỗi kênh. Đây là dữ liệu dựng theo hợp đồng.

## T077 · Mốc bản tin khách

Hai ca DeliveryTest trước sửa đều lấy quá 24 giờ sau đăng xuất. V23 lưu awaiting_first_digest riêng, không phụ thuộc giờ chỉnh cài đặt. Khi nâng từ V22, mốc không tròn phút là lúc rời phiên. Với mốc tròn phút, ưu tiên bản tin đã lưu, sau đó đối chiếu thời điểm kết thúc phiên còn lưu. Nếu phiên đã bị dọn và kết thúc đúng phút, dữ liệu cũ không thể phân biệt hoàn toàn với lần chốt trống. V23 coi mốc này là lần chốt. Các lần chuyển mới ghi trạng thái trực tiếp.

Sau sửa, hai ca đăng xuất rồi đổi giờ hoặc bật lại sau 48 giờ đều loại kết quả trước 25 giờ, lấy kết quả trước 23 giờ và không lặp khi chuyển 07:00 sang 09:00 cùng ngày. Mốc tiếp theo cách 26 giờ vẫn lấy kết quả phát sinh sau mốc cũ một giờ, kể cả khi changed_at trùng last_cutoff.

Lượt Maven 19:06:43 giờ Việt Nam ngày 01/01/2027 đạt 20/20 ca, không bỏ qua ca nào. Chạy từ backend với `.\mvnw.cmd "-Dtest=DeliveryTest,HighlightlyPenaltyIT,HighlightlyDetailIT,NotificationMigrationTest,PushContractTest,SessionIsolationIT,RoleMigrationIT,EventPublicationTest,NotificationRegressionTest,ReminderTest,InboxContractTest" test`. Đây là kết quả hồi quy backend, tách riêng với 20 ô SC-007 Real.
