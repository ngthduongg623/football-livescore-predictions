# Nghiệm thu 003 sau triển khai

Các lệnh chạy từ thư mục gốc bằng PowerShell. Các bước dưới đây gồm cả những đợt nghiệm thu sau T061. Bộ test cũ chạy thành công chưa đủ chứng minh tính năng mới.

## Chuẩn bị Demo

Cần Docker Compose v2, JDK 21, Node từ 24.15 đến dưới 25 và npm. Dùng môi trường thử riêng, cổng 3000 và 8025 trống. Chuẩn bị .env theo [README](../../README.md), đặt POSTGRES_PASSWORD và giữ POSTGRES_DB=football. Dùng dữ liệu mẫu, khóa VAPID thử riêng và bộ nhận push giả trong kiểm thử tự động. Không dùng khóa thật trong mã nguồn.

~~~powershell
docker compose up -d --build --wait
docker compose ps
Push-Location backend
.\mvnw.cmd test
Pop-Location
Push-Location frontend
npm.cmd ci
npm.cmd run test:unit
npm.cmd run build
npx.cmd playwright install chromium
$env:E2E_DOCKER='1'
npm.cmd run test:e2e -- --workers=1
Remove-Item Env:E2E_DOCKER
Pop-Location
~~~

Mở http://localhost:3000/?date=2026-12-28 và xác minh hai tài khoản A/B qua Mailpit ở http://127.0.0.1:8025. Dùng một trận mẫu lưu được M của đội X trong giải G và một trận khác không liên quan. Bộ kiểm thử tích hợp phải đưa các phiên bản cố định qua đường xuất bản thật trên cơ sở dữ liệu thử với đồng hồ điều khiển được. Trang simulations chỉ dùng xem mô phỏng, không phải nguồn phát tin. Không mở đường dẫn điều khiển thử trong production.

## Nâng cấp phân quyền trên cơ sở đã có (T010)

Thử trước trên bản sao đã sao lưu. Dừng tiến trình ghi trong cửa sổ nâng cấp. Chạy từ gốc kho mã bằng tài khoản quản trị của cơ sở đích với biến kết nối PostgreSQL đã cấu hình, không đưa mật khẩu vào lịch sử lệnh. Chọn đúng một schema cho mỗi lần chạy, public cho Real hoặc free_archive cho Free.

~~~powershell
psql -X -v ON_ERROR_STOP=1 --single-transaction -c "SET search_path TO public" -f db/init/production/roles.sql
~~~

Với Free thay public bằng free_archive. Kiểm tra đúng cơ sở và schema trước khi chạy. Script cấp lại quyền sở hữu các đối tượng đã biết cho football_<schema>_flyway và thu hồi quyền web trên các bảng đó. Cấu hình bí mật riêng cho các vai trò qua kênh quản trị. Trước khi phục vụ lại, chạy Flyway migrate bằng vai trò flyway của schema đó với cả classpath:db/migration và classpath:db/production để chạy afterMigrate.sql. Không khởi động ứng dụng giữa hai bước. Nếu lỗi, giữ dịch vụ dừng và phục hồi bản sao trước nâng cấp.

Xác minh lịch sử đến V23 và kiểm tra quyền theo RoleMigrationIT. Vai trò web đọc fixture và ghi favorite_league, import ghi fixture và football_event nhưng không đọc khóa đẩy, sender cập nhật delivery.attempt và không ghi fixture. Không dùng thông tin đăng nhập flyway cho web. Chạy kiểm thử biệt lập từ backend bằng .\mvnw.cmd "-Dtest=RoleMigrationIT,NotificationMigrationTest,RequestPolicyIT" test.

## Thử sớm Web Push (T003)

Từ backend với JDK 21, chạy .\mvnw.cmd "-Dtest=PushSmokeTest#browser" "-Dpush.smoke=true" test. Trong 15 phút mở http://127.0.0.1:18763 trên chính máy thử bằng Chrome hoặc Firefox. Địa chỉ loopback chỉ dùng thử cục bộ. Chọn cấp quyền, đóng tab trong 15 giây, giữ trình duyệt hoạt động và bấm thông báo T003 để xác nhận. Nếu không thấy tin, ghi lại trạng thái gửi và thử lại bằng lần chạy mới. Không dùng kết quả chuẩn bị yêu cầu ngoại tuyến để kết luận đã nhận tin thật.

Để xác minh tự động trên Chrome đã cài, dùng hai cửa sổ PowerShell. Từ backend chạy .\mvnw.cmd "-Dtest=PushSmokeTest" "-Dpush.smoke=true" "-Dpush.verifyDisplay=true" test. Khi thấy OPEN, từ thư mục gốc chạy node frontend/tests/push-smoke.mjs trong vòng hai phút. Dùng hồ sơ tạm, không dùng hồ sơ cá nhân. Worker kiểm tra nội dung thật sau khi đóng tab, gọi showNotification rồi truy vấn getNotifications theo thẻ duy nhất. Chỉ tính đạt khi có VERIFIED và Maven thành công. Nếu Chrome không trả về thông báo, dùng bước xác nhận thủ công ở trên.

Khi thử ngoài máy cục bộ, dùng trang HTTPS thử độc lập, khóa VAPID thử và trình duyệt hỗ trợ. Cấp quyền, đăng ký worker, đóng tab, gửi một tin mẫu. Ghi trình duyệt, giờ gửi và giờ hiển thị thực vào validation.md trước khi kết thúc nền tảng. Không lưu bí mật. Thử sớm không thay SC-004.

## Bật Web Push cho Demo từ T041

Mặc định PUSH_ENABLED=false. Dùng một cặp khóa VAPID P-256 riêng cho từng môi trường. Trong .env cục bộ đặt PUSH_ENABLED=true, VAPID_PUBLIC_KEY ở dạng base64url không đệm của điểm công khai 65 byte, VAPID_PRIVATE_KEY ở dạng base64url của khóa riêng 32 byte, VAPID_SUBJECT là URI mailto liên hệ. Không dùng khóa JWT. Không đưa .env vào Git hoặc in cấu hình đã nội suy ra nhật ký. Chỉ tiến trình sender nhận khóa riêng. Bản production cần cấp SENDER_PASSWORD cho vai trò sender của schema tương ứng và dùng kết nối cùng cơ sở dữ liệu với web.

~~~powershell
docker compose --profile push up -d --build --wait
docker compose --profile push ps
~~~

Đặt PUBLIC_ORIGIN trùng địa chỉ HTTPS người dùng truy cập. Dùng localhost cho phát triển. Mở Cài đặt, chọn giờ Việt Nam khi là khách và bấm Bật thông báo đẩy. Trình duyệt phải xác nhận đăng ký trong 60 giây. Kiểm tra lại trạng thái sau khi tải lại. Nếu thay khóa công khai hãy tắt và đăng ký lại. Giữ sender hoạt động để xác nhận đăng ký và gửi tin. Khi chỉ kiểm tra giao diện và hộp tin có thể chạy cấu hình mặc định.

## Ma trận xác minh

1. **SC-001** Thử M, X, G, MX, MG, XG, MXG. M xuất hiện đúng một lần trên đầu với đủ lý do, không vượt bộ lọc, thứ tự các trận khác và bảng xếp hạng giữ nguyên. Thử thêm giải trùng tên và bỏ từng lựa chọn.
2. **SC-002** Ghi 20 thay đổi hợp lệ cách nhau đủ để quan sát từng lần. Đối chiếu đồng hồ nhận với trang lịch, chi tiết, chuông và hộp tin. Cả 20 đồng bộ trong 30 giây. Chèn 1–0 lặp, 0–0 cũ rồi đính chính mới 0–0, chỉ thêm hai tin cho cả chuỗi. Ngắt nguồn trên 120 giây rồi nối lại, kiểm tra mốc xác nhận và không gửi dồn. Thử rollback, nhập kho, chuyển nguồn và hai worker cạnh tranh.
3. **FR-006/013** Tạo 25 tin, mở danh sách vẫn hiện 25, đọc cùng tin hai lần còn 24. Chỉ tải 20 tin, thêm tin 26 giữa hai lần làm mới rồi đánh dấu tất cả. Tin 26 phải được đọc. Thêm tin 27 sau khi máy chủ chốt, thử lại cùng mã. Chỉ tin 27 chưa đọc. Kiểm tra sát trước và đúng 720 giờ kể cả khi mở trang. Lỗi ghi phải khôi phục trạng thái.
4. **SC-003** Chạy hai phần độc lập theo [API](contracts/api.md).
   - **4a (US1)** Tắt đẩy, lặp 10 lần A → khách → B trên hai tab. Thử Back, hết phiên, đổi mật khẩu, thiếu CSRF, sai view, con trỏ và ID tài khoản khác. Không lộ tin hoặc bộ đếm A.
   - **4b (US2)** Bật đẩy, lặp 10 lần chuyển phiên với lượt gửi đang chờ. Từ chối đăng ký của trình duyệt khác, thử thách hết hạn hoặc đã dùng. Không hiện tin A cho khách hoặc B.
5. **SC-004** Trên thiết bị thật hỗ trợ HTTPS dùng khóa VAPID thử, cấp quyền, đóng tab. Đo từ lúc xác nhận, mốc nhắc hoặc giờ gửi đến khi hiển thị. Ghi cả giờ xếp hàng và bàn giao. Thử Retry-After vượt giây 40, kiểm tra dừng gửi và không gia hạn deadline. Ghi riêng 20 lượt cho thành viên và 20 lượt khách bằng các hồ sơ thử độc lập hoặc nhiều ngày. Mỗi nhóm đạt ít nhất 19/20 trong 60 giây. Khi tắt phải đạt 0/20 tin mới. Kiểm tra đổi giờ trước/sau mốc, ngày trống, bị chặn, thu hồi quyền, lỗi 410 và gửi lại. Kết quả giả lập hoặc mã HTTP thành công không thay cho phép đo này.
   - Kiểm tra ví dụ FR-009 có 12 trận, đếm 10 trận gồm 1 thiếu tỷ số. Thử hai biên khoảng, ngày trống, nguồn thiếu. Đăng xuất 06:30, chốt 07:00, loại trận xác nhận 06:20 và tính trận 06:40. Đăng nhập rồi đăng xuất và đổi giờ sang 08:00 cùng ngày không tạo bản tin thứ hai.
6. **SC-005** Mời 5 khách và 5 thành viên tự đổi giao diện, bật/tắt đẩy rồi nêu trạng thái cuối. Ít nhất 9/10 hoàn thành trong một phút không trợ giúp. Tải lại và đổi phiên để đối chiếu [giao diện](contracts/ui.md).
7. **SC-006** Dùng hồ sơ mới, hệ điều hành tối, kiểm tra lần đầu vẫn sáng. Chạy bộ chữ theo đặc tả ở cả hai giao diện, 4 độ đậm, đứng/nghiêng, NFC/NFD. Kiểm tra phông thực dùng trên từng mẫu chữ và ảnh chụp ở 320px/desktop. Chặn riêng Be Vietnam Pro để kiểm tra Noto Sans. Không có lỗi dấu hay phông ngoài dự kiến.
8. **SC-007** Chạy 10 loại × bật/tắt với đẩy được cấp quyền. Mỗi loại bật có một tin mỗi kênh, tắt không có tin và không gửi bù khi bật lại. Chuyển giờ trận 20:00 sang 21:00 trước 19:45, chỉ nhắc lúc 20:45. Thử hoãn, hủy, bỏ yêu thích, thẻ đỏ bị rút, phạt đền rồi bàn thắng. Chỉ có cú đá không được sinh tin quyết định phạt đền.

9. **Tải thử T063** Cho 1.000 tài khoản theo một giải, mỗi tài khoản một thiết bị, bật mọi loại. Phát 20 thay đổi cách nhau 10 giây với bộ nhận giả. Yêu cầu 20.000 tin và 20.000 lượt bàn giao duy nhất, không lỗi cấp thứ tự, ít nhất 95% vào hàng đợi trong 5 giây và tất cả bàn giao trước giây 40. Ghi cấu hình máy, kích thước lô và độ trễ. Không thay phép đo ở mục 5.

Lưu kết quả theo SC, phiên bản nguồn, thời điểm và độ trễ, không ghi thông tin nhận dạng. Đối chiếu mẫu Real được phép sử dụng trước khi công bố độ phủ. Lập hai bảng SC-007, mỗi bảng 10 loại × 2 trạng thái. Real chỉ đạt khi đủ 20/20 bằng chứng đạt từ nguồn thật. Loại thiếu bằng chứng, kể cả phạt đền, ghi “Chưa đạt”.


## Triển khai theo giai đoạn

1. Sao lưu, thử phục hồi và kiểm tra quyền sau V23. Chạy web với PUSH_ENABLED=false, sender dừng và REAL_SYNC_ENABLED=false. Dùng đường xuất bản tích hợp của EventPublicationTest trên cơ sở thử để kiểm tra một thay đổi, một tin dù khớp nhiều lý do, trạng thái đọc và đổi phiên. Không thêm API thử vào ứng dụng.
2. Trên môi trường Real thử có nguồn hợp lệ, bật REAL_SYNC_ENABLED=true và kiểm tra phiên bản lịch trước khi đến mốc nhắc. ReminderScheduler dùng chung điều kiện football.ingestion.enabled, chỉ chạy trong profile real ngoài production, prod, coverage, probe và free. Đây không phải công tắc nhắc độc lập. Không chạy hai bộ nhập. Kiểm tra đổi giờ, hủy và bỏ theo dõi. Giữ đẩy tắt khi chưa đạt.
3. Bật đẩy Demo như trên. Với môi trường khác phải cấu hình lại profile sender, JDBC và vai trò theo cùng cơ sở và schema của web. Không dùng mặc định demo,sender. Cấp riêng VAPID_PRIVATE_KEY và SENDER_PASSWORD cho sender. Chỉ mở rộng sau khi xác nhận đăng ký, gửi và tắt trên thiết bị thử. Chưa xác nhận đủ 10 loại Real, xem [coverage](coverage.md).

Theo dõi các dòng notification theo tiến trình. source_age_ms đo từ mốc mà bộ nhập cung cấp đến commit, unknown nếu thiếu. Nếu bộ nhập dùng giờ lấy mẫu thì không biết độ trễ từ sân. inbox_ms tính từ đầu ghi sự kiện đến commit. duplicate_snapshot và duplicate=event tách bản nhập lặp và sự kiện xung đột. Web lấy mẫu pending, oldest_ms mỗi 10 giây kể cả khi sender dừng. queue_age_ms đo lúc kết thúc lần gửi, thành công ở DEBUG và lỗi ở WARN. Theo dõi error theo nhóm import, worker, gone, rate_limit, timeout, upstream, rejected. Không bật ghi payload, khóa, cookie hay endpoint.

## Dừng và khôi phục

1. Với Demo dùng `docker compose --profile push stop sender`. Tắt PUSH_ENABLED trên web, khởi động lại web và kiểm tra sender vẫn dừng. Dừng mọi bản sao gửi trước khi bảo trì. Lượt đã rời máy chủ có thể vẫn tới thiết bị. Công tắc web không tự xóa lượt cá nhân đã xếp hàng.
2. Giữ nguyên hộp tin, yêu thích, phiên và đăng ký. Trước khi mở lại, tạm ngừng các tiến trình ghi và đăng ký, chờ các giao dịch cũ kết thúc. Chạy ở đúng schema bằng tài khoản bảo trì. Lệnh hủy cả lượt đang chờ trong thời gian dừng và yêu cầu xác nhận chưa hoàn tất.

~~~sql
BEGIN;
UPDATE delivery SET status='CANCELLED' WHERE status IN ('PENDING','SENDING');
DELETE FROM push_challenge;
COMMIT;
~~~

3. Kiểm tra không còn PENDING/SENDING cũ rồi bật sender và web cùng bộ khóa. Mở lại tiến trình ghi. Không chuyển CANCELLED về PENDING hoặc phát lại sự kiện lịch sử. Yêu cầu đang xác nhận phải đăng ký lại. Kiểm tra một sự kiện mới, hộp tin cũ còn nguyên và tuổi hàng đợi giảm. Nếu sai, dừng sender và giữ web đọc được dữ liệu.
4. Chạy `.\mvnw.cmd "-Dtest=NotificationLoadTest" test` từ backend để diễn tập hết hạn. Ngày 01/01/2027, bộ nhận giả dừng hai đợt, dịch mốc hạn trong PostgreSQL thử sang quá hạn 1 giây, khởi động xử lý lại. Không có lượt nào trong 2.000 lượt cũ được nhận, 1.000 lượt mới đến đủ. Đây là kiểm tra nhánh hết hạn. Quy trình hủy chủ động ở bước 2 dành cả cho lượt chưa hết hạn.

Xem [kết quả kiểm thử và giới hạn](validation.md).
