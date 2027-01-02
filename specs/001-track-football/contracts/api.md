# Hợp đồng HTTP cho P1 và P2

Spring Boot phục vụ `GET /api/v1` qua cùng nguồn với Next.js. Tất cả tuyến bên
dưới có tiền tố `/api/v1`. Không cần đăng nhập. Hợp đồng này quy định giao tiếp
giữa giao diện và dịch vụ. [Mô hình và tập trạng thái](../data-model.md)

## Chế độ Docker

GET /api/v1/health trả status và mode khi kết nối được cơ sở dữ liệu, độc lập với danh mục.
FREE là dữ liệu lịch sử tách khỏi REAL. is_current trong schema Free chỉ mùa mới hơn
của cặp lịch sử. Khi chưa tải chi tiết, FREE trả kết quả với stale=true,
danh sách diễn biến rỗng và thống kê null. DEMO, REAL và SIMULATION giữ quy tắc cũ.

## Quy ước

- JSON UTF-8, tên trường camelCase, mã định danh là chuỗi. Thời điểm ISO 8601 UTC,
  ngày dạng YYYY-MM-DD, `tz` là tên IANA. Tham số có `?` sau tên là tùy chọn.
  Vắng bộ lọc giải nghĩa là lấy tất cả giải được hỗ trợ. `seasonId` luôn gắn một giải.
- Phản hồi thật thành công có `data` và `meta` với `mode="REAL"`,
  `confirmedAt` và `stale`. Với nhiều nguồn con, dùng mốc cũ nhất của dữ liệu
  đang hiển thị, kèm mốc riêng trên bảng. Nếu lần làm mới thất bại, giữ bản
  đã công bố, đặt `stale=true`. Trường chưa xác nhận trả `null`. 0 là số hợp lệ.
- Riêng hồ sơ kiểm thử `demo` trả `meta.mode="DEMO"` cho các tuyến tra cứu.
  Hiện nhãn “Dữ liệu mẫu” và loại toàn bộ dữ liệu này khỏi báo cáo độ phủ thật.
  Tuyến mô phỏng luôn dùng chế độ SIMULATION trong mọi môi trường.
- Kết quả rỗng trả 200 và danh sách rỗng khi đã có dữ liệu của phạm vi truy vấn.
  Nếu không thể xác nhận dữ liệu và chưa có bản cũ, trả 503. Lỗi trả đối tượng
  `error` chứa `code`, `message` tiếng Việt và `retryable` kiểu boolean.
  Dùng 400 cho ngày, múi giờ, bộ lọc hoặc tham số sai, 404 cho mã không tồn tại,
  409 cho phiên bản kịch bản hết hiệu lực và 503 cho dữ liệu chưa sẵn sàng.
  Không trả nội dung lỗi thô của nhà cung cấp.

## Tra cứu thật

| Đường dẫn | Tham số truy vấn | Nội dung data |
|---|---|---|
| `/leagues` | Không | Danh sách giải gồm id, name, country, seasons với id, label, current và stages có id, name, groupCode, hasTable |
| `/matches` | date, tz, leagueId? | Kiểm tra phạm vi ngày trước khi trả danh sách Match theo giải rồi giờ tăng dần, giờ chưa biết đứng cuối nhóm |
| `/matches/{matchId}` | Không | Detail đầy đủ |
| `/leagues/{leagueId}/standings` | seasonId, stageId? | seasonId, stageId, hasTable, publishedAt, confirmedAt, rows theo thứ tự chính thức |
| `/search` | q, page?, size? | items, page, total. Mỗi mục có type, id, name và các trường ngữ cảnh leagueId, seasonId, team, position nếu áp dụng |
| `/teams/{teamId}` | seasonId | team, seasonId, squad, squadPartial, upcoming, results, form |
| `/players/{playerId}` | seasonId, teamId | player, team, seasonId, position, appearances, goals, assists, teams trong mùa để chuyển đội |

**Kiểu dữ liệu chung**

- `Ref` gồm id và name. `Match` gồm id, league, seasonId, stageId, round,
  home, away, kickoffAt, scheduledDate, status, minute, score và penalties.
  `Match.minute` luôn có mặt. Với REAL và DEMO, trả `null` trên lịch, chi tiết
  và hồ sơ đội. Với SIMULATION, trả phút nguyên không âm do kịch bản cung cấp
  hoặc `null` nếu chưa có. Phút 0 hợp lệ. `events[].minute` là phút của sự kiện.
  league, home, away dùng Ref. Các cặp tỷ số là đối tượng số nguyên home, away
  hoặc null khi chưa có. Giữ ngày dự kiến khi chưa có giờ. `Detail` thêm events
  và stats. Mỗi event có id, period, minute, addedMinute, kind, teamId, player,
  relatedPlayer, revoked. Sắp theo hiệp, phút, bù giờ và thứ tự nguồn. Hai cầu
  thủ là Ref hoặc null. stats có home và away, mỗi bên có possessionPct, shots,
  shotsOnTarget, corners, yellowCards, redCards. Thiếu cả bên thì trả các giá trị null.
- Khi tỷ số cuối được đính chính, lịch trả kết quả mới. Chi tiết trả 503 kèm
  quyền thử lại cho đến khi có diễn biến và thống kê được xác nhận cho lần sửa đó.
- Trong bảng xếp hạng, `team.active` cho biết đội còn tham dự mùa đang chọn.
  Nếu có đội ngừng tham dự, trả `meta.stale=true`, giữ thứ hạng và thời điểm
  xác nhận bảng đã công bố cho đến khi nhận được bảng hợp lệ mới.
- Mỗi dòng bảng có rank, team, played, won, drawn, lost, goalsFor, goalsAgainst,
  goalDifference, points. Bỏ qua stageId khi chỉ có một lựa chọn, yêu cầu chọn
  khi có nhiều giai đoạn. Giai đoạn loại trực tiếp trả hasTable=false và rows rỗng.
- Tìm chuỗi con sau khi bỏ khoảng trắng hai đầu và so sánh không phân biệt
  hoa thường. q dài 1–100 ký tự. page bắt đầu từ 1, size mặc định 20, tối đa 50.
  Sắp theo name, type, id rồi phạm vi đội và mùa. type là LEAGUE, TEAM hoặc PLAYER.
  Mỗi lựa chọn cầu thủ xác định rõ đội và mùa. Tên trùng vẫn trả các mã riêng.
- Khi có danh mục và lịch nhưng chưa công bố cầu thủ, hồ sơ đội trả 200 với
  `squad=null` và `meta.stale=true`. Giữ nguyên lịch, kết quả và phong độ đã xác nhận.
- `squadPartial=true` khi công bố mẫu trận, kể cả khi `squad=[]` cho đội ngoài mẫu.
- squad gồm Ref cầu thủ và position. upcoming và results là danh sách Match.
  form có matches tối đa năm trận kèm outcome W/D/L theo đội, played, won,
  drawn và lost. teams trong hồ sơ là danh sách Ref. Từ chối tổ hợp đội và mùa
  không hợp lệ. Tất cả mốc giờ được định dạng trên giao diện theo cùng múi giờ.

**Phạm vi ngày của GET /matches**

Sau khi xác thực cú pháp ngày, múi giờ và giải, dùng khoảng ngày theo
[mô hình dữ liệu](../data-model.md#trạng-thái-trận-và-quy-tắc-tính) của giải đã chọn.
Nếu bỏ `leagueId`, dùng hợp các khoảng của các giải. Gộp các khoảng liền kề hoặc
giao nhau, sắp theo ngày bắt đầu. Cả hai ngày biên đều thuộc phạm vi.

- Với REAL, biên mùa xác định ngày hợp lệ. Lịch công bố của ban tổ chức
  hoặc xác nhận phạm vi đầy đủ của nguồn mới chứng minh ngày đã có lịch.
  Kiểm tra cả khoảng ngày địa phương quy đổi theo múi giờ. Đủ trang API
  hoặc có trận ở ngày muộn hơn không chứng minh một ngày trống.
- Ngày đã xác nhận cho mọi giải áp dụng và không có trận trả 200 với `data: []`.
  Nếu chưa xác nhận hết, trả 200 kèm `meta.unconfirmedLeagueIds` (mảng ID
  chuỗi) và các trận đã biết, kể cả khi danh sách rỗng. Áp dụng khi đã có
  bản lịch mùa nhưng thiếu bằng chứng của ngày. Giữ bản đã xác nhận và
  `stale=true` khi làm mới thất bại. Khi chưa có bản lịch nào, áp dụng 503.
- Ngày đúng cú pháp nhưng ngoài mọi khoảng trả 400 với `DATE_OUT_OF_RANGE`,
  `retryable: false` và `error.supportedRanges` theo ví dụ dưới đây.
- Chưa xác nhận được phạm vi hoặc dữ liệu lịch và chưa có bản cũ trả 503
  với `retryable: true`. Khi có bản cũ, áp dụng quy tắc `stale` ở trên.

Ví dụ khi chọn ngày 2024-01-01 và phạm vi hỗ trợ của giải như sau.

```json
{
  "error": {
    "code": "DATE_OUT_OF_RANGE",
    "message": "Ngày nằm ngoài phạm vi dữ liệu",
    "retryable": false,
    "supportedRanges": [{"from": "2025-08-15", "to": "2027-05-30"}]
  }
}
```

Ví dụ khi một ngày hợp lệ nằm trong phạm vi đã đồng bộ và không có trận.

```http
GET /api/v1/matches?date=2026-07-02&tz=Asia%2FHo_Chi_Minh
```

```json
{
  "data": [],
  "meta": { "mode": "REAL", "confirmedAt": "2026-07-02T07:00:00Z", "stale": false }
}
```

<a id="mo-phong"></a>

## Mô phỏng

| Đường dẫn | Đầu vào | Phản hồi |
|---|---|---|
| `/simulations` | Không | data là danh sách scenarioId, version, name, durationSeconds. meta.mode bằng SIMULATION |
| `/simulations/{scenarioId}/snapshot` | version, runId, elapsedSeconds | Trạng thái đầy đủ của mọi trận ở mốc đã yêu cầu, gồm cả chi tiết. Cấm dùng bộ nhớ đệm HTTP |

`runId` là UUID mới cho mỗi lần chạy. `elapsedSeconds` là số nguyên không âm,
giới hạn ở thời lượng kịch bản. Tại giây 0 trả trạng thái đầu. Cùng đầu vào
cho cùng bản dữ liệu. Ví dụ phản hồi tại mốc đính chính của kịch bản kiểm thử.

```json
{
  "meta": {
    "mode": "SIMULATION",
    "scenarioId": "goal-review",
    "version": "1",
    "runId": "cba19b51-43f1-4cd6-b130-a21de529ee74",
    "revision": 8,
    "confirmedSecond": 70,
    "finished": false
  },
  "data": [
    {
      "id": "sim-1", "league": {"id": "sim-l", "name": "Giải mẫu"},
      "seasonId": "sim-s", "stageId": "sim-stage", "round": "1",
      "home": {"id": "sim-a", "name": "Đội A"}, "away": {"id": "sim-b", "name": "Đội B"},
      "kickoffAt": null, "scheduledDate": null, "status": "FIRST_HALF", "minute": 12,
      "score": {"home": 0, "away": 0}, "penalties": null,
      "events": [
        {"id": "sim-e1", "period": "FIRST_HALF", "minute": 11, "addedMinute": 0,
         "kind": "GOAL", "teamId": "sim-a", "player": null, "relatedPlayer": null, "revoked": true}
      ],
      "stats": {
        "home": {"possessionPct": null, "shots": 2, "shotsOnTarget": 1, "corners": 0, "yellowCards": 0, "redCards": 0},
        "away": {"possessionPct": null, "shots": 1, "shotsOnTarget": 0, "corners": 0, "yellowCards": 0, "redCards": 0}
      }
    }
  ]
}
```

1. Chỉ áp dụng bản đúng mode, scenarioId, version và runId đang hoạt động, có
   revision lớn hơn bản đã nhận. Trạng thái ban đầu chấp nhận cả revision 0.
   Đổi đồng thời tỷ số và diễn biến cho danh sách và chi tiết. Phản hồi trùng
   hoặc cũ không làm mới đồng hồ. Bản mới có thể hạ tỷ số.
2. Sinh mốc xác nhận ít nhất mỗi 10 giây khi kịch bản chạy bình thường, kể cả
   khi không có sự kiện mới. confirmedSecond là số giây từ đầu lần chạy tới
   mốc xác nhận. Hiển thị giờ bắt đầu cộng confirmedSecond. Tính tuổi dữ liệu
   theo đồng hồ đếm thời gian chạy độc lập với thời gian thi đấu.
3. Khi mất kết nối, báo ngay và giữ trạng thái cuối. Sau hơn 120 giây không có
   xác nhận mới, báo trễ kể cả khi vẫn nhận bản trùng. Khi kết nối lại, lấy bản
   đầy đủ tại mốc hiện tại. Chỉ bỏ cảnh báo khi bản hợp lệ còn mới. Khi nhận
   finished=true, dừng truy vấn và đồng hồ cảnh báo cho lần chạy đã kết thúc.
4. Với lỗi 409, yêu cầu chọn lại kịch bản. Khi chạy lại, bỏ mọi kết quả của
   lần trước kể cả phản hồi còn trên đường truyền.
