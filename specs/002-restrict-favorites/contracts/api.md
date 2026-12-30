# Hợp đồng HTTP và giao diện 002

Tiền tố `/api/v1` qua rewrite cùng nguồn của Next.js. JSON UTF-8, ID dạng chuỗi,
ngày YYYY-MM-DD, tz IANA, thời điểm UTC ISO 8601. Phản hồi có nội dung dùng
`data` và `meta.mode` hoặc `error.code/message/retryable` bằng tiếng Việt theo
[001](../../001-track-football/contracts/api.md). HTTP 204 không có body.
Mọi tuyến auth và favorites dùng Cache-Control: private, no-store.

## Quyền và trình tự

1. Tách chuỗi lọc GET công khai 001 gồm health, leagues, standings, matches,
   search, teams, players và simulations. Không đọc JWT trên các tuyến này.
   Chỉ mở các phương thức và đường dẫn đã khai báo. Mặc định từ chối phần còn lại.
2. GET `/auth/csrf` trả 200 với data.token và cookie đối chiếu của Spring
   CookieCsrfTokenRepository. Dùng bộ xử lý token tương ứng dạng trả về.
   Gửi X-XSRF-TOKEN kèm cookie và kiểm tra Origin đúng PUBLIC_ORIGIN cho mọi
   POST, PUT, DELETE. Cấp lại token CSRF sau đăng nhập hoặc đăng xuất.
3. Đăng nhập thành công đặt cookie JWT HttpOnly, Path=/api/v1, SameSite=Lax,
   không Domain, Secure bắt buộc production. Tên riêng theo mode. Chỉ ngoại lệ
   Secure cho HTTP localhost development. Spring đọc JWT từ cookie trên tuyến riêng.
   JWT của phiên mới dùng tên football_{mode}_{viewId}. Cookie HttpOnly
   football_{mode}_view chỉ chọn phiên, có cùng đường dẫn và thời hạn 30 phút.
   Backend xác minh JWT và đối chiếu viewId với phiên trong DB. Khi không có
   bộ chọn, cookie football_{mode} cũ vẫn dùng được tới khi hết hạn hoặc bị thu hồi.
   Đăng xuất thu hồi phiên và xóa đúng cookie JWT cùng tên, đường dẫn. Không
   xóa bộ chọn chung vì có thể đã thuộc lần đăng nhập mới. Bộ chọn một mình
   không cấp quyền và tự hết hạn. Không trả JWT trong JSON.
4. Trước khi ghi yêu thích hoặc đăng xuất, gửi X-Session-View lấy từ phiên đang
   hiển thị. Nếu cookie chuyển sang tài khoản khác thì từ chối thao tác cũ,
   không tự gửi lại. Mọi truy vấn lấy chủ từ phiên. Từ chối trường accountId
   do khách gửi. Chỉ hiện dữ liệu sau khi xác nhận phiên và viewId tương ứng.

## Tài khoản

| Phương thức và tuyến | Đầu vào | Thành công |
|---|---|---|
| POST /auth/register | email | 202, thông báo chung kể cả email trùng |
| POST /auth/verification/resend | email | 202 nếu tiếp nhận, phản hồi chung |
| POST /auth/verify | token, password | 204, chưa đăng nhập |
| POST /auth/login | email, password | 200, data gồm viewId, email, expiresAt |
| GET /auth/session | cookie phiên | 200, cùng dữ liệu như login |
| POST /auth/logout | phiên và X-Session-View | 204, chỉ thu hồi phiên hiện tại |
| POST /auth/forgot-password | email | 202, thông báo giống nhau kể cả không tồn tại |
| POST /auth/reset-password | token, newPassword | 204, thu hồi mọi phiên |

Không nhận mật khẩu ở bước register. Chỉ verify hợp lệ mới đặt mật khẩu ban đầu.
Email đang chờ, chưa tồn tại hoặc sai mật khẩu cùng trả 401 INVALID_CREDENTIALS
khi đăng nhập. Hiện hướng dẫn chung kiểm tra thư và gửi lại. Yêu cầu gửi lại
không tiết lộ trạng thái tài khoản. Mã chưa ACTIVE, hết hạn hoặc đã thay thế trả
400 INVALID_LINK, không tiêu thụ mã khác. Mở trang xác minh trên máy khác được
phép sau khi lấy CSRF mới. Không tự đăng nhập hoặc tự lưu ở cả hai thiết bị.

Đăng ký, gửi lại, xác minh, đăng nhập, quên và đặt lại không cần phiên cũ. Dùng
PUBLIC_ORIGIN cố định tạo `/auth/verify#token=…` và `/auth/reset#token=…`.
Trang đọc fragment vào bộ nhớ rồi xóa khỏi lịch sử, không có phân tích bên thứ ba,
Referrer-Policy: no-referrer. Chỉ POST khi người dùng xác nhận, GET của trình
quét thư không tiêu thụ mã. Không đưa mã vào liên kết quay lại.

## Yêu thích

| Phương thức và tuyến | Kết quả |
|---|---|
| GET /favorites | 200, data gồm viewId, teams và matches đã lưu trực tiếp, độc lập với ngày |
| GET /favorites/matches?date=YYYY-MM-DD&tz=Asia%2FHo_Chi_Minh | 200, data gồm viewId và matches theo lịch 001, mỗi trận thêm savedDirectly và savedTeamIds. data.teamIds và data.matchIds là hai tập ID đã lưu trực tiếp trên mọi ngày, cùng giao dịch đọc với lịch |
| PUT hoặc DELETE /favorites/teams/{teamId} | 204, thêm hoặc bỏ riêng đội |
| PUT hoặc DELETE /favorites/matches/{matchId} | 204, thêm hoặc bỏ riêng trận |

Mỗi phần tử teams có id, name, leagueId, leagueName, seasonId, seasonLabel,
available. Chọn mùa đã công bố mới nhất mà đội tham gia, nếu cùng mùa thì
ưu tiên giải có leagueId nhỏ nhất. Đây là ngữ cảnh điều hướng, không đổi khóa
lưu đội. Mỗi phần tử matches có id, home, away (id và name), leagueId, seasonId,
kickoffAt, scheduledDate, available. Trận chưa biết giờ có kickoffAt null.
Dùng id của từng mảng để dựng dấu lưu, không cần gọi hồ sơ từng mục.
Mục đã xác nhận ngừng công bố chỉ trả id và available=false, cho bỏ lưu,
không mở chi tiết. Lỗi đọc nguồn tạm thời không được biến thành mất mục.
Nếu chưa có dữ liệu xác nhận trả 503, nếu có bản cũ giữ meta.stale và
meta.confirmedAt như 001. Mảng rỗng khi chủ chưa lưu gì.

Cả bốn tuyến cần phiên hợp lệ. PUT và DELETE không có body, lặp lại cùng ý định
trả 204. Kiểm tra đối tượng thuộc nguồn đang công bố khi thêm. Luôn cho bỏ
mục của chính mình dù đối tượng không còn hiển thị. Không có tuyến thay toàn bộ
danh sách. Truy vấn ngày giữ meta.confirmedAt, stale và lỗi nguồn của 001.

| HTTP | Mã | Cách xử lý |
|---|---|---|
| 400 | INVALID_INPUT, INVALID_LINK | Sửa dữ liệu hoặc xin liên kết mới, kể cả mã sai mục đích, hết hạn hay đã dùng |
| 401 | INVALID_CREDENTIALS, SESSION_REQUIRED | Sai đăng nhập trả chung. Phiên thiếu, hết hạn hay bị thu hồi thì bỏ dữ liệu riêng và mời đăng nhập |
| 403 | REQUEST_REJECTED | Origin hoặc CSRF sai thì chặn trước thao tác |
| 404 | TARGET_NOT_FOUND | Không có đội hoặc trận hợp lệ khi thêm |
| 409 | SESSION_CHANGED | Bỏ thao tác và nạp lại phiên, không chuyển ý định sang tài khoản mới |
| 429 | RATE_LIMITED | Hiển thị thời gian chờ theo Retry-After |
| 503 | UNAVAILABLE | Không xác nhận lưu, giữ trạng thái đã xác nhận của đúng phiên, cho thử lại |

## Giao diện và quyền riêng tư

- Provider tại app/layout.js dùng privateApi riêng vì lib/api.js hiện chỉ đọc GET
  có meta. Kiểm tra phiên ở lần mở, khi quay lại tab, pageshow và sau đổi tài khoản.
  Khi hết hạn cục bộ, đăng xuất, nhận 401 hoặc thông báo đổi phiên giữa tab, hủy
  yêu cầu cũ và xóa ngay dấu lưu, danh sách, thông tin riêng. Che nội dung khi
  pagehide, kiểm tra lại trước khi hiện. Phát sự kiện giữa tab không mang token.
  Trên mọi trang đang hiện dữ liệu riêng, kể cả lịch, hồ sơ và chi tiết, kiểm tra
  GET /auth/session mỗi 20 giây. Giới hạn hiển thị đến mốc sớm hơn giữa expiresAt
  và 30 giây tính từ lúc bắt đầu yêu cầu xác nhận thành công gần nhất. Không gia hạn
  bằng phản hồi cũ. Che ngay khi mất mạng, lỗi kiểm tra hoặc hết thời hạn. Bỏ phản hồi
  không cùng viewId, nạp lại sau xác nhận mới. Backend chặn ngay sau thu hồi.
  Không dùng nhịp này để tải danh sách.
- Shell có lối vào đăng nhập và /favorites. Đặt nút lưu cạnh liên kết MatchCard,
  tại MatchDetail và hồ sơ đội. Có nhãn bằng chữ, aria-pressed, thao tác bàn phím,
  báo đang tải, rỗng, lỗi và thông báo thử lại. Không gắn nút cho SIMULATION.
- Khách được mời đăng nhập hoặc đăng ký. Giữ đường dẫn nội bộ, ngày, bộ lọc, vị trí
  cuộn và tiêu điểm khi hủy, lỗi hoặc thành công. Chỉ cho phép đường dẫn nội bộ
  đã kiểm tra, bổ sung /favorites?date=… vào danh sách quay lại từ chi tiết.
  Không tự lưu. Chỉ cập nhật sau xác nhận, đọc lại khi thao tác hoàn tất và khi
  mở trang. Nếu mất kết nối giữa chừng, đối chiếu trước khi người dùng thử lại.
