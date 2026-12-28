# Mô hình dữ liệu bóng đá

[Đặc tả](spec.md) · [Hợp đồng đọc](contracts/api.md)

## Khóa và phạm vi

PostgreSQL 19 lưu bản công bố thật trong `football`. Bộ mẫu nằm trong
`football_demo` với cùng lược đồ Flyway. Mỗi tiến trình kết nối đúng một cơ sở
dữ liệu theo hồ sơ chạy. Kịch bản trực tiếp mô phỏng được đọc từ tệp riêng.

Dùng khóa nội bộ `id` kiểu bigint, biểu diễn dưới
dạng chuỗi trên API. Với giải, đội, trận và cầu thủ, đặt ràng buộc duy nhất
`(provider, external_id)` trên từng bảng. Giữ nguyên khóa khi tên, ngày thi đấu
hoặc đội của cầu thủ thay đổi. Dùng khóa ngoại cho các tham chiếu bên dưới.

Mỗi tập dữ liệu công bố lưu `import_id`, `fetched_at`, `source_updated_at` nếu
có và thời điểm xác nhận `confirmed_at`. Lưu thời điểm theo `timestamptz`.
Phân biệt thời điểm nguồn công bố và thời điểm lấy dữ liệu thành công.

| Bảng | Trường chính và quan hệ | Ràng buộc |
|---|---|---|
| league | id, provider, external_id, name, country | Đối chiếu cả tên giải và nước khi thiết lập |
| season | id, league_id, start_year, starts_on, ends_on, label, is_current, coverage | Ngày bắt đầu và kết thúc theo nguồn, starts_on ≤ ends_on. Duy nhất (league_id, start_year), tối đa một mùa hiện tại cho mỗi giải |
| stage | id, season_id, name, group_code, has_table | Duy nhất (season_id, name, group_code), dùng mã chung cho vòng không chia bảng |
| team | id, provider, external_id, name | Cho phép trùng tên |
| participation | season_id, team_id, active | Khóa ghép theo mùa và đội. Giữ dòng lịch sử, chỉ xác nhận dữ liệu mới của đội đang tham dự |
| player | id, provider, external_id, name | Cùng cầu thủ giữ một id qua chuyển nhượng |
| player_season_team | player_id, season_id, team_id, position, appearances, goals, assists | Khóa ba trường đầu, tham chiếu participation. Số liệu của đúng đội |
| fixture | id, provider, external_id, season_id, stage_id, round, home_id, away_id, kickoff_at, scheduled_date, schedule_zone, status, home_goals, away_goals, home_pen, away_pen, finished_at, detail_revision | Hai đội khác nhau và thuộc mùa, giai đoạn thuộc mùa. Giữ ngày dự kiến khi chưa có giờ |
| match_event | fixture_id, event_key, period, minute, added_minute, ordinal, kind, team_id, player_id, related_player_id, revoked | Duy nhất (fixture_id, event_key). Người liên quan có thể thiếu, đội là một trong hai bên |
| match_stats | fixture_id, team_id, possession_pct, shots, shots_on_target, corners, yellow_cards, red_cards | Một dòng mỗi đội mỗi trận, thống kê toàn trận |
| table_snapshot | id, stage_id, published_at, confirmed_at, import_id | Một bản gồm toàn bộ các đội cùng giai đoạn và thời điểm |
| table_row | snapshot_id, team_id, rank, played, won, drawn, lost, goals_for, goals_against, goal_difference, points | Duy nhất (snapshot_id, team_id). Giữ điểm và thứ tự công bố kể cả khi có án phạt |
| import_run | id, provider, scope, generation, started_at, lease_until, completed_at, status, page_cursor, error_code | Phạm vi gồm loại dữ liệu và khóa giải/mùa hoặc trận. Thứ tự lần nhập tăng trong từng phạm vi |

### Quy tắc nhập và công bố

- Kiểm tra đội đang tham dự trong giao dịch công bố lịch, cầu thủ và bảng,
  kể cả khi nội dung trùng lần trước. Từ chối bản sai và giữ mốc xác nhận cũ.
- Khi đổi đội, mùa, giai đoạn, đính chính tỷ số cuối hoặc rời trạng thái hoàn tất,
  tăng `detail_revision` và vô hiệu hóa chi tiết cũ trong cùng giao dịch.
  Chỉ công bố phản hồi chi tiết nếu phiên bản còn khớp sau khi khóa trận.
- Với cầu thủ, lần nhập bị ngắt do hết lượt có `error_code=QUOTA` và giữ
  thứ tự ưu tiên ở đợt sau. Lỗi dữ liệu cục bộ chuyển xuống cuối lượt.
- Tải đủ trang vào vùng tạm gắn với lần nhập. Kiểm tra cấu trúc, đội và mùa
  trước khi công bố. Chỉ một tác vụ đồng bộ cho cùng phạm vi tại một thời điểm.
  Khóa theo phạm vi khi ghi, so sánh thế hệ nhập với lần đã công bố, bỏ bản cũ.
  Khi có thời điểm nguồn, từ chối dữ liệu lùi mốc. Việc nhận lại cùng nội dung
  chỉ thay đổi mốc xác nhận, không nhân dòng.
- Trong một giao dịch ngắn, cập nhật theo khóa, thay toàn bộ tập con đã xác minh
  và ghi trạng thái thành công. Với bảng xếp hạng, đọc bản công bố thành công mới
  nhất của từng giai đoạn. Nếu lỗi giữa các trang, giữ bản cũ, ghi lỗi và tiếp tục
  từ trang còn thiếu nếu nguồn xác nhận cùng phiên bản dữ liệu. Nếu thứ tự hoặc
  nội dung trang có thể đã thay đổi, nhập lại toàn bộ phạm vi. Khi bị giới hạn
  quyền trên một trang, đánh dấu lần nhập thất bại, giữ nguyên bản đã công bố.
- Ưu tiên mã sự kiện của nguồn. Khi thiếu mã, thay cả danh sách sự kiện của trận
  trong giao dịch, dùng khóa theo vị trí trong bản đầy đủ. Không ghép hai cầu thủ
  bằng tên hoặc coi hai sự kiện cùng phút là một. Với bàn bị hủy, giữ sự kiện
  có nhãn đính chính và lấy tỷ số đã xác nhận.
- Trường số chưa biết dùng `NULL`, kể cả khi thiếu cả dòng thống kê. Đếm từ 0,
  kiểm tra kiểm soát bóng trong 0–100 và số cú sút trúng đích không vượt tổng
  khi đã biết cả hai. Điểm và hiệu số có thể âm. Thiếu dữ liệu toàn tập do lỗi
  tải khác với một giá trị thiếu trong tập đã đối chiếu.
- Dùng chỉ mục duy nhất có điều kiện trên `season(league_id) WHERE is_current`
  và `import_run(scope, provider) WHERE status = 'RUNNING'`. Khi đổi mùa, gỡ cờ mùa
  cũ và đặt cờ mùa mới trong một giao dịch. Mỗi lần nhập có mã riêng, giới hạn
  thời gian giữ quyền chạy bằng `lease_until`. Tác vụ tiếp quản phải khóa phạm vi,
  đánh dấu lần hết hạn là thất bại và cấp `generation` mới. Chỉ lần đang chạy
  có quyền còn hiệu lực mới được công bố.
- Chỉ mục đọc theo `fixture(kickoff_at, season_id)`, ngày dự kiến khi chưa có giờ,
  hai chỉ mục theo mùa, đội nhà hoặc khách và thời gian. Lập chỉ mục cho tên
  đã chuẩn hóa hoa thường nếu đo thấy cần. Tra bảng và hồ sơ theo khóa ghép.

## Trạng thái trận và quy tắc tính

- Dùng `season.starts_on` và `season.ends_on` kiểu `date` làm mốc lịch của mùa.
  Với mỗi giải, lấy khoảng từ đầu mùa liền trước đến cuối mùa hiện tại. Mở rộng
  hai đầu nếu trận thuộc hai mùa có ngày địa phương nằm ngoài khoảng này do
  đổi lịch hoặc múi giờ. Dùng ngày dự kiến nếu chưa có giờ. Khi thiếu mốc nguồn,
  giữ bản đã công bố gần nhất hoặc báo chưa sẵn sàng nếu chưa có bản nào.
- Phút hiện tại của trận mô phỏng lấy từ trạng thái kịch bản. Trong dữ liệu tra cứu,
  `match_event.minute` và `match_event.added_minute` chỉ mô tả thời điểm sự kiện.
- Từ `SCHEDULED` có thể sang `POSTPONED`, `CANCELLED` hoặc `FIRST_HALF`.
  Trận hoãn có thể trở lại lịch mới với cùng mã. Trận chưa xác định giờ giữ
  ngày dự kiến và đứng cuối nhóm. Với giờ đã biết, lọc theo khoảng nửa mở
  từ đầu ngày đến đầu ngày kế tiếp trong múi giờ người xem.
- Luồng điển hình là `FIRST_HALF → HALF_TIME → SECOND_HALF → FINISHED`.
  Có thể qua `EXTRA_TIME` và `PENALTIES` trước khi kết thúc. `SUSPENDED` có thể
  quay lại hiệp tương ứng hoặc chuyển sang hoãn/hủy. Cho phép nguồn thật bỏ qua
  các bước trung gian khi hai lần đồng bộ cách nhau. Bộ lọc đang diễn ra chỉ
  gồm hai hiệp, nghỉ giữa hiệp, hiệp phụ và luân lưu.
- Lưu tỷ số hết thời gian thi đấu kể cả hiệp phụ. Bàn luân lưu là cặp riêng.
  Trận 1–1, luân lưu 4–3 hiển thị đủ hai cặp. Tính thắng cho đội nhà và thua
  cho đội khách. Không cộng luân lưu vào thống kê bàn thắng.
- Lấy tối đa năm trận `FINISHED` trong đúng giải và mùa có đội đang xem, mới
  nhất trước theo thời điểm kết thúc, dùng giờ đá khi thiếu mốc kết thúc rồi
  mã trận để phân định. Xét từ phía đội, dùng tỷ số luân lưu khi có. Ví dụ
  thắng luân lưu, hòa, thua, thắng sân khách và thắng sân nhà cho 3 thắng,
  1 hòa, 1 thua. Hiển thị đúng cỡ mẫu. Mẫu rỗng có nhãn riêng.
- Cầu thủ ghi 2 bàn cho A và 3 bàn cho B có hai dòng cùng mùa. Khi mở từ B
  chỉ lấy dòng của B. Hồ sơ cho phép chọn lại A. Bảng dùng thứ hạng gốc.

## Kịch bản và lần chạy mô phỏng

Kịch bản là tài nguyên chỉ đọc của Spring Boot. Mỗi bản có `scenarioId`,
`version`, tên, thời lượng, danh sách trận mẫu và các mốc gồm giây bắt đầu,
mã trận mẫu, phiên bản, trạng thái xác nhận, tỷ số và sự kiện. Mã trận mẫu
dùng tiền tố `sim-`, không liên kết khóa ngoại tới dữ liệu thật.

Mỗi lần chạy thuộc một phiên giao diện. Giữ `runId` mới, `scenarioId`, phiên bản,
mốc bắt đầu, trạng thái hiện tại và lần xác nhận cuối trong layout mô phỏng.
Máy chủ tính trạng thái từ kịch bản và số giây đã trôi, không ghi phiên vào cơ sở
dữ liệu. Chuyển từ chọn kịch bản sang đang chạy rồi kết thúc. Chạy lại xóa
trạng thái cũ, đặt lại đồng hồ và đổi `runId`. Thoát chế độ kết thúc lần chạy.

Mỗi bản đầy đủ có `revision` tăng theo mốc xác nhận của kịch bản, kể cả mốc
xác nhận không có bàn mới. Ví dụ phiên bản 7 báo 1–0, bản 8 hủy bàn và xác nhận
0–0. Nhận lại bản 7 vẫn giữ 0–0. Thời gian trễ tính từ lần xác nhận hợp lệ,
độc lập với thời điểm có bàn thắng. Xem [hợp đồng mô phỏng](contracts/api.md#mo-phong).
