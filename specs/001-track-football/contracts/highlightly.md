# Hợp đồng nhập Highlightly cho Real

Thiết kế cho [001](../plan.md). Giữ tương thích [API đọc](api.md), [giao diện](ui.md)
và quyền truy cập của 002. Chỉ backend gọi GET tới `https://soccer.highlightly.net`
với `x-rapidapi-key` từ `HIGHLIGHTLY_API_KEY`. Tắt chuyển hướng, giới hạn thời gian
kết nối và đọc. Không ghi khóa, header hay toàn bộ phản hồi vào báo cáo.

## Dữ liệu vào và quy tắc chuẩn hóa

| Đường dẫn và tham số | Kiểm tra và ánh xạ |
|---|---|
| `/leagues?countryName=England` và bốn nước còn lại | So ID, tên, nước và `seasons[].season` theo [danh mục](../research.md). Cấu hình mùa hiện hành từng giải và mùa liền trước theo năm bắt đầu, kiểm tra biên ngày trước khi đổi mùa. |
| `/matches?leagueId=33973&season=2026&limit=100&offset=0` | Kiểm tra `league.id/season`, `id`, `homeTeam.id`, `awayTeam.id`, `round`. Tách giai đoạn và vòng, không đưa play-off vào bảng mùa chính. Đọc `date` có offset thành UTC. Giữ ngày dự kiến cho trận hoãn. |
| `/matches/{id}` | Mảng đúng một trận khớp ID, đội, mùa và phiên bản lịch. Lấy `events` và `statistics` của cùng trận. Bỏ qua `predictions`. |
| `/standings?leagueId=33973&season=2026` | `groups[].standings[]` theo bảng, giữ `position`, `team.id`, `points` và `total.games/wins/draws/loses/scoredGoals/receivedGoals`. Với bảng ALL duy nhất, bỏ hậu tố mùa đúng năm như `26/27`, nhận `LaLiga` và `Primera División` riêng cho ID 119924. Áp dụng FR-008. Thiếu thành tích bắt buộc thì giữ bảng đầy đủ trước đó. Không xếp lại theo điểm. |
| `/lineups/{matchId}`, `/players?name=...` | Tìm ID ứng viên. Chỉ ghép ID đã kiểm chứng. Danh sách dự bị hoặc kết quả tìm kiếm không xác nhận đầy đủ đội hình mùa. |
| `/players/{id}`, `/players/{id}/statistics` | Đọc `profile.position.main` khi có. Chọn `perCompetition` theo `type=national league`, `season=26/27`, `league`, `club` qua bí danh đã xác minh trong mùa. Lấy `gamesPlayed`, `goals`, `assists`. Tách đội chuyển nhượng. Dòng mơ hồ hoặc trùng phạm vi phải báo lỗi. |

Đọc `state.description` theo danh sách ánh xạ trạng thái đã kiểm thử.
`Finished` thành `FINISHED` khi `state.score.current` có đủ hai số nguyên
không âm theo thứ tự nhà–khách. Tách `penalties`, kiểm tra tỷ số trước luân lưu.
Trạng thái lạ hoặc cách tính tỷ số chưa rõ phải cách ly. Không suy diễn từ
`clock` hay số bàn trong sự kiện. Giữ phút bù giờ từ `events[].time`, loại
`type`, đội, cầu thủ, người kiến tạo hoặc thay ra và thứ tự gốc. Không suy ra
ID từ tên. Bàn bị hủy có nhãn riêng.

Ghép thống kê bằng `team.id`, đọc `displayName/value` cho `Possession` (%),
`Shots on target`, `Corners`, `Yellow cards`, `Red cards` (số đếm).
Nếu thiếu tổng, thử `/statistics/{matchId}` trong ngân sách. Chỉ nhận tổng
trực tiếp đúng đơn vị toàn trận đã kiểm chứng. Giữ null khi thiếu, kể cả khi
hai cách cộng tình cờ khớp. Không biến null thành 0.

## Phân trang, lỗi và hạn mức

- Với danh sách `data` dùng `pagination.offset/limit/totalCount`. Tăng offset theo
  số dòng nhận được. Xác nhận đúng offset, không trùng ID, tổng ổn định và
  số ID duy nhất bằng tổng. Trang rỗng sớm, thay đổi tổng hoặc sai phạm vi
  làm hỏng cả lần nhập. Không ghép các trang qua nhiều đợt nếu thiếu phiên bản.
- Kiểm tra HTTP, cấu trúc và `plan` kể cả khi trả 200. Thiếu khóa, 401/403,
  hạn chế gói, 400 và sai dữ liệu lần lượt ghi `MISSING_KEY`, `AUTH`,
  `PLAN_RESTRICTION`, `BAD_REQUEST`, `INVALID_DATA`. Không thử lại lỗi cấu hình.
- Ghi nhận mỗi lần gọi trước khi gửi, kể cả retry. Dùng mức nhỏ hơn giữa
  ngân sách bền vững và `x-ratelimit-requests-remaining`. 429 hoặc chạm dự phòng
  dừng cả đợt với `QUOTA`. Tôn trọng Retry-After. Timeout/5xx thử lại tối đa
  hai lần với thời gian chờ tăng dần nếu còn lượt. Không giả định khởi động
  lại sẽ cấp lại quota. Không dùng endpoint `/status` của API-Football.

## Thăm dò và bằng chứng

Hồ sơ `probe` xuất `probe-report.json` riêng. Từng cặp ghi `OBSERVED`,
`MISSING` hoặc `NOT_CHECKED` kèm bằng chứng và lý do cho từng điều kiện.
Không cấp quyền đồng bộ. Kiểm tra đường dẫn trường tổng sút do nguồn trả
cho cả hai đội trên một trận kết thúc có sự kiện. Không dùng tổng suy ra. Trạng thái thiếu tổng trong probe không chặn FR-007.

Khi không có tệp đăng ký cho cặp giải–mùa, dùng `mode=MATCH` và `matchId` của
trận kết thúc mới nhất trong mẫu lịch. Kiểm tra ID hai bên đúng thứ tự với
`/lineups/{matchId}`. Mỗi bên có ít nhất một ID cầu thủ, không trùng nhau.
Lưu tập ID từng đội, chỉ hiển thị mẫu này với nhãn chưa đầy đủ. Không thay
bản đăng ký đầy đủ bằng mẫu. Đối chiếu hồ sơ bằng ID cầu thủ của trận.
Chỉ nhận thống kê giải quốc nội duy nhất đúng mùa, giải và CLB của cầu thủ đó.
Thử tối đa ba hồ sơ theo thứ tự đội hình. Nếu nhãn CLB khác lịch, chỉ dùng
bí danh trong mẫu khi hai ID đá chính khác nhau của cùng bên có cùng nhãn
trên dòng duy nhất đúng giải quốc nội và mùa, đều có số lần ra sân dương.
Lưu tập ID đá chính từng bên trong `starterIds`, đối chiếu lại hai ID và nhãn
trong `clubEvidence` trước khi kích hoạt. Giữ số liệu riêng của cả hai cầu thủ.
Nếu hồ sơ thiếu vị trí hoặc chưa tải hồ sơ, dùng vị trí từ đội hình của trận
đúng ID nếu có. Không dùng CLB hiện tại để suy ra
CLB của mùa trước. Thiếu số liệu giữ null. Vẫn cần ít nhất một hồ sơ đạt mục player.

Khi có tệp, với mỗi đội, lấy danh sách đăng ký đầu mùa và mọi bổ sung đến mốc kiểm tra
do ban tổ chức giải công bố. Ghi URL, ngày hiệu lực, ngày lấy và mã của từng
cầu thủ trong nguồn đối chiếu. Dùng liên kết ID đã xác minh với Highlightly,
giữ cả người đã rời đội. So hai tập ID theo đội–giải–mùa. Chênh lệch, thiếu
đợt đăng ký hoặc ánh xạ chưa xác nhận đều chặn `roster`. Chỉ dùng tài liệu
này làm bằng chứng đối chiếu. Không nhập tay kết quả hoặc tự ghép theo tên.

## Hiệu lực bằng chứng

Mốc tính là lúc lấy từng bằng chứng, theo UTC. Đây là giới hạn vận hành đề
xuất cho gói BASIC, không phải cam kết cập nhật của Highlightly.

| Loại | Mùa hiện tại | Mùa trước |
|---|---|---|
| Lịch và bảng | 24 giờ | 7 ngày |
| Chi tiết đã kết thúc | 7 ngày | 30 ngày |
| Hồ sơ mẫu và đội hình đã đối chiếu | 7 ngày | 30 ngày |
| Biên mùa và ánh xạ định danh | 30 ngày | 30 ngày |

Hết hạn tại đúng ngưỡng. Đổi nguồn, mùa, phiên bản ánh xạ hoặc thế hệ dữ liệu
thì bỏ bằng chứng liên quan ngay. Đính chính trận hủy bằng chứng chi tiết,
thay đổi đăng ký hủy bằng chứng đội và hồ sơ liên quan. Chỉ dùng lại bằng
chứng cùng phạm vi, cùng phiên bản và còn hạn. Kiểm tra lại khi công bố,
không gia hạn bằng cách ghi lại báo cáo. Nếu phải chia nhiều ngày, hoàn tất
phần ít biến động trước rồi cập nhật lịch và bảng cuối cùng.

## Báo cáo coverage

Sau US1–4, `coverage` chạy đúng bộ chuẩn hóa và kiểm tra của các bộ nhập
trong chế độ không công bố. Không dùng kết luận của probe làm PASS.
Nhận UUID mới qua `FOOTBALL_COVERAGE_RUN_ID`. Tệp `coverage-report.json` gồm `provider=highlightly`, `runId`, `checkedAt` UTC,
`remaining`, `passed`, `rows`. Mỗi dòng có `league`, `leagueId`, `season`,
`period`, `checkedAt`, `error`, bằng chứng ID, mốc lấy và kết quả từng mục
`PASS`, `FAIL` hoặc `NOT_CHECKED`. Ghi cả các mục chưa chạy khi bị ngắt.

Mỗi dòng chứa `checks` với năm khóa bên dưới. Mỗi giá trị có `status`,
`fetchedAt`, `expiresAt` và bằng chứng. Mục chưa chạy có thể thiếu mốc.
`expiresAt` là hạn sớm nhất trong các bằng chứng của mục. `checkedAt` cấp
báo cáo là thời điểm kết thúc kiểm tra. Dùng `leagueId` và `season` dạng số,
`period` là `current` hoặc `previous`. Đối chiếu đúng danh mục cấu hình.

1. `schedule` xác nhận biên, đủ trang hiện có và một kết quả đúng đội, ngày, tỷ số.
2. `standings` xác nhận bảng đầy đủ, thứ hạng, điểm và thành tích theo đội.
3. `details` xác nhận cùng một trận kết thúc có diễn biến và sút trúng đích
   cho mỗi đội. Ghi cả hai trường tổng sút, dùng null khi thiếu.
4. `player` xác nhận ít nhất một hồ sơ đúng đội có lần ra sân và bàn thắng.
5. `roster` kiểm tra tập ID từng đội theo chứng từ mùa hoặc hai đội của mẫu MATCH.

Chỉ trả mã 0 và `passed=true` khi đủ đúng 10 cặp duy nhất dự kiến và mọi mục
đều PASS. Còn lại trả khác 0. Lưu báo cáo mới nguyên tử, không ghi đè dữ liệu
nghiệp vụ. Tách kết quả kiểm tra nguồn khỏi nghiệm thu người dùng SC-001–006.
Backend lưu kết quả theo runId, chỉ cho bắt đầu đợt mới bằng báo cáo PASS
tạo trong 15 phút vừa qua, đúng UUID được yêu cầu và còn hiệu lực. Kiểm tra
lại từng bằng chứng trước kích hoạt. Nếu hết hạn, chạy coverage mới cho
cùng dữ liệu, cập nhật liên kết sau khi xác thực. Không dùng lại runId cũ.
