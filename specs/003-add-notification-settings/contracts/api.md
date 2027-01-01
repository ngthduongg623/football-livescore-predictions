# Hợp đồng HTTP dự kiến

Tiền tố /api/v1 qua Next.js. Giữ ApiResponse gồm data và meta cho GET, ID bóng đá là chuỗi, thời gian ISO 8601. Phản hồi riêng dùng private, no-store. Mọi thay đổi kiểm tra Origin và X-XSRF-TOKEN như 002. Yêu cầu tài khoản dùng phiên hiện hành, X-Session-View khi ghi và data.viewId khi đọc. Không nhận accountId do client chọn.

| Phương thức và đường dẫn | Đầu vào và kết quả |
|---|---|
| GET /favorites | Giữ teams, matches, viewId. Thêm leagues gồm id, tên và trạng thái khả dụng theo mẫu đội |
| PUT hoặc DELETE /favorites/leagues/{id} | ID dương của giải, không body. Thêm/bỏ lặp lại trả 204. Cho bỏ mục không còn khả dụng |
| GET /favorites/matches?date=YYYY-MM-DD&tz=Asia%2FHo_Chi_Minh | Bổ sung leagueIds đầy đủ và savedLeagueId có thể null trên từng trận, giữ savedDirectly và savedTeamIds. Hợp ba lý do không trùng trận |
| GET /favorites/search?q=…&page=1 | Phiên đăng nhập, 20 dòng mỗi trang. Sắp xếp giải và đội yêu thích trước khi cắt trang, giữ thứ tự gốc trong nhóm. Trả viewId, items, page, total, missingPlayerSeasons. GET /search công khai giữ nguyên. |
| GET /notifications?before=…&limit=20 | before là con trỏ tùy chọn theo seq, limit 1–50. Trả items mới trước, nextCursor, unreadCount toàn tài khoản, viewId. meta chứa giờ máy chủ, lần xác nhận nguồn gần nhất, trạng thái trễ theo nguồn |
| PUT /notifications/{id}/read | 204 khi đã đọc hoặc vừa đọc. ID ngoài tài khoản hoặc hết hạn trả 404 |
| PUT /notifications/read-all | Body {operationId} là UUID mới cho mỗi lần bấm. Khóa dòng account_inbox, chốt last_seq tại lần xử lý đầu và cập nhật mọi trang đến mốc đó trong cùng giao dịch. Không dùng mốc từ lần tải danh sách. Gửi lại cùng mã trong phiên trả 204 mà không đánh dấu tin mới. Tải lại bộ đếm sau 204 |
| GET /notifications/preferences | Trả viewId và đủ 10 mục gồm kind, enabled, version và khả năng cung cấp theo nguồn |
| PUT /notifications/preferences/{kind} | Body {enabled,version}, trả 204. Xung đột phiên bản trả 409, tải lại trước khi sửa tiếp |
| GET /push/config | Công khai khóa VAPID công cộng và tình trạng hỗ trợ, không trả bí mật |
| GET /push/device | Theo cookie thiết bị, trả enabled, guestTime kiểu HH:mm, generation và trạng thái liên kết, không trả endpoint. Thiết bị mới mặc định tắt |
| PUT /push/device | Body {enabled,guestTime,generation,subscription?}. Khi đăng ký mới cần endpoint HTTPS, keys.p256dh và keys.auth. Tắt vẫn giữ giờ. Trả 200 với trạng thái đã lưu hoặc 202 khi cần xác minh đăng ký mới |
| POST /push/device/confirm | Worker trả {challenge} dùng một lần trong 60 giây, kèm cookie thiết bị và CSRF. Trả 204 khi xác nhận thành công. Thử thách hết hạn trả 409 |
| POST /push/device/bind | Liên kết thiết bị đã xác thực với phiên sau đăng nhập, kiểm tra view và generation, trả 204. Đăng xuất tháo liên kết trong luồng auth kể cả nếu client không gọi thêm |
| GET /push/deliveries/{id} | Worker cùng nguồn lấy nội dung một lượt gửi bằng cookie thiết bị, kiểm tra lại phiên cho tin riêng. Trả title, body, tag, đường dẫn nội bộ và hạn hiển thị. 404 khi không còn quyền |

Tin gồm id, seq, kind, fixtureId, home, away, league, season, round/group nếu có, nội dung thay đổi, confirmedAt, createdAt, expiresAt, readAt hoặc null, nguồn và cờ mô phỏng. Không trả thông tin tài khoản khác. Đọc lại trang đầu sau khi ghi. Không dùng con trỏ của tài khoản trước.

Mã cố định theo FR-005 gồm REMINDER_15, START, SCORE, RED_CARD, PENALTY_AWARDED, POSTPONED, CANCELLED, RESCHEDULED, FINISHED, CORRECTION. Tên hiển thị tiếng Việt theo [đặc tả](../spec.md).

## Bảo vệ thiết bị và lỗi

Cho phép khách truy cập riêng các đường dẫn cấu hình, thiết bị và lượt gửi khách. Cấp cookie bí mật ngẫu nhiên HttpOnly, SameSite và Secure khi triển khai qua HTTPS. Xác minh quyền sở hữu đăng ký mới bằng thử thách gửi tới subscription và xác nhận cùng cookie trước khi kích hoạt. Không chiếm đăng ký bằng cách gửi lại endpoint. Giới hạn tần suất, độ dài và trường hợp lệ. Không cache API trong worker.

Giữ error.code, message tiếng Việt, retryable. Dùng 400 cho tham số sai, 401 cho thiếu phiên, 403 cho kiểm tra nguồn hoặc CSRF thất bại, 404 cho mục không truy cập được, 409 cho trạng thái cũ, 429 khi quá giới hạn và 503 khi tạm mất dịch vụ. Tách lỗi phiên khỏi lỗi phiên bản tùy chọn. Khi ghi thất bại giữ giá trị đã xác nhận và cho thử lại.
