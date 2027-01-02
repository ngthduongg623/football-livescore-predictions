# Biên bản kiểm chứng dữ liệu và nghiệm thu

## T144 · Thăm dò Highlightly ngày 30/12/2026

**Dừng trước khi chuyển nguồn.** Hồ sơ `probe` hoàn thành lúc 00:17:36
giờ Việt Nam (2026-12-29T17:17:36Z). Gói BASIC dùng 50 lượt, còn 7 theo
header cuối. PostgreSQL riêng `hly001probe_pg19` có 0 dòng ở import_run,
publication và provider_batch. Kết quả `SAMPLE_COMPLETE` chỉ xác nhận đã
thăm dò xong. T062, T066, T120 và T166 vẫn mở.

Mỗi cặp đọc một trang `/matches` (offset 200 mùa hiện tại, 0 mùa trước),
hai trận đã kết thúc qua `/matches/{id}`, `/statistics/{id}` cho trận đầu
và `/players/{id}/statistics` cho một ID lấy từ sự kiện. Báo cáo cục bộ
`backend/target/reports/probe-report.json` chỉ lưu mẫu. Tất cả ID dưới đây
thuộc Highlightly. Cột trận lần lượt ghi ID trận, số sự kiện có đội hợp lệ,
ID đội nhà và khách với số sút trúng đích trong ngoặc. Cột cầu thủ ghi ID
và các dòng ứng viên theo mùa với số trận/bàn. Không cộng số liệu giữa CLB.

| Giải (ID) | Mùa | Biên ngày và nguồn | Trận · sự kiện · đội (trúng đích) | Cầu thủ · CLB (giải, trận/bàn) |
|---|---|---|---|---|
| Premier League (33973) | 2026/27 | [2026-08-21](https://www.premierleague.com/en/news/4468487/dates-for-202627-premier-league-season-confirmed) → [2027-05-30](https://www.premierleague.com/en/news/4468487/dates-for-202627-premier-league-season-confirmed) | 1325438390 · 14 · 40781 (4) / 36526 (4)<br>1325436688 · 15 · 29718 (4) / 635630 (3) | 3024378 · Tottenham Hotspur (Premier League, 10/3) |
| Premier League (33973) | 2025/26 | [2025-08-15](https://www.premierleague.com/en/news/4171848) → [2026-05-24](https://www.premierleague.com/en/news/4171848) | 1173825932 · 13 · 41632 (9) / 54397 (3)<br>1173825081 · 15 · 40781 (2) / 39079 (1) | 134267 · MISSING |
| La Liga (119924) | 2026/27 | [2026-08-15](https://www.laliga.com/es-GB/noticias/horarios-de-la-primera-jornada-de-laliga-ea-sports-2026-27) → [2027-05-30](https://www.laliga.com/calendario-2026-2027/laliga-easports) | 1336548195 · 18 · 467132 (3) / 461175 (9)<br>1336468201 · 12 · 460324 (3) / 465430 (3) | 62284453 · Real Sociedad (LaLiga, 10/0)<br>FC Barcelona (LaLiga, 0/0) |
| La Liga (119924) | 2025/26 | [2025-08-15](https://www.laliga.com/noticias/horarios-de-la-primera-jornada-de-laliga-ea-sports-2025-26) → [2026-05-24](https://www.laliga.com/es-PE/noticias/horarios-de-la-jornada-38-de-laliga-ea-sports-2025-26) | 1183910282 · 17 · 454367 (8) / 451814 (4)<br>1183909431 · 17 · 453516 (6) / 450963 (4) | 52153689 · Atlético de Madrid (LaLiga, 31/4) |
| Serie A (115669) | 2026/27 | [2026-08-22](https://www.legaseriea.it/serie-a/news/date-orari-e-programmazione-tv-delle-prime-cinque-giornate) → [2027-05-30](https://www.legaseriea.it/serie-a/news/le-date-della-stagione-2026-2027) | 1319237153 · 17 · 427986 (11) / 417774 (3)<br>1319243110 · 21 · 440751 (8) / 416072 (3) | 4911459 · Cagliari Calcio (Serie A, 16/2) |
| Serie A (115669) | 2025/26 | [2025-08-23](https://img.legaseriea.it/vimages/67eac2ea/197-date%20di%20inizio%20e%20conclusione%20Serie%20A%20Enilive%202025-2026.pdf#page=1) → [2026-05-24](https://img.legaseriea.it/vimages/67eac2ea/197-date%20di%20inizio%20e%20conclusione%20Serie%20A%20Enilive%202025-2026.pdf#page=1) | 1172885577 · 18 · 429688 (3) / 423731 (7)<br>1172884726 · 17 · 428837 (5) / 422880 (3) | 50082585 · Hellas Verona (Serie A, 21/0) |
| Bundesliga (67162) | 2026/27 | [2026-08-28](https://www.bundesliga.com/en/bundesliga/news/calendar-for-2026-27-season-world-cup-34676) → ? | 1340512153 · 22 · 164176 (6) / 143752 (8)<br>1340507898 · 12 · 147156 (5) / 138646 (5) | 7650230 · Bayer 04 Leverkusen (Bundesliga, 14/1) |
| Bundesliga (67162) | 2025/26 | [2025-08-22](https://www.bundesliga.com/en/bundesliga/news/fixtures-2025-26-release-june-bayern-munich-dortmund-leverkusen-32514) → [2026-05-25](https://www.bundesliga.com/en/bundesliga/news/wolfsburg-paderborn-to-contest-play-off-for-place-in-2026-27-bundesliga-37445) | 1315150651 · 14 · 137795 (6) / 158219 (1)<br>1181710447 · 12 · 138646 (3) / 141199 (9) | 61262586 · SC Paderborn 07 (Bundesliga Playoffs, 2/0)<br>SC Paderborn 07 (2. Bundesliga, 22/0)<br>SC Paderborn 07 II (Regionalliga West, 2/1) |
| Ligue 1 (52695) | 2026/27 | [2026-08-21](https://ligue1.com/fr/articles/l1_article_5284-ligue-1-mcdonald-s-le-calendrier-de-la-saison-26-27) → [2027-06-06](https://ligue1.com/fr/articles/l1_article_3793-calendrier-26-27-reprise-fixee-le-week-end-du-23-aout) | 1321431882 · 18 · 80778 (5) / 81629 (4)<br>1321430180 · 22 · 69715 (5) / 95245 (7) | 59496738 · RC Strasbourg Alsace (Ligue 1, 14/4) |
| Ligue 1 (52695) | 2025/26 | [2025-08-15](https://ligue1.com/fr/articles/l1_article_2891-programmation-tv-j1-l1-2526) → [2026-05-29](https://ligue1.com/fr/articles/l1_article_4679-barrages-25-26-toutes-les-infos) | 1315143843 · 17 · 72268 (10) / 905397 (2)<br>1315142992 · 10 · 905397 (0) / 72268 (0) | 13832308 · AS Saint-Étienne (Ligue 1/Ligue 2 Playoffs, 3/0)<br>AS Saint-Étienne (Ligue 2, 11/1)<br>Stade Brestois 29 (Ligue 1, 5/1) |

- **Biên mùa** · Probe ban đầu ghi OBSERVED cho hai mùa Premier League.
  Đối chiếu lịch chính thức sau probe lúc 00:22 giờ Việt Nam bổ sung bảy cặp
  vào seasons.json mà không gọi lại API. Tính cả play-off với Ligue 1 và
  Bundesliga. Bundesliga 2026/27 còn NOT_CHECKED vì lịch chung ghi hai mốc
  31/05 và 01/06/2027 cho lượt về. Biên mùa không xác nhận từng ngày trống.
- **Cú sút** · Cả 10 cặp là MISSING. Cả 20 trận có sự kiện và số trúng đích
  hai bên. Không thấy tổng trực tiếp ở `statistics[].statistics[]` theo
  `displayName` trong chi tiết hay ở 10 phản hồi thống kê riêng. Không suy
  tổng qua cộng nhóm hoặc đếm cú sút. Không kết luận toàn bộ giải thiếu dữ liệu.
- **Hồ sơ** · 134267 thiếu dòng giải quốc nội đúng mùa trong phản hồi (MISSING).
  Chín ID còn lại NOT_CHECKED vì chưa xác minh liên kết đội và giải.
  Ví dụ 61262586 có dòng play-off và giải khác, chưa đủ bằng chứng Bundesliga.
- **Đội hình** · NOT_CHECKED cho cả 10 cặp. Các URL dưới đây được rà soát
  ngày 30/12/2026. Chưa có chuỗi đầy đủ gồm đăng ký đầu mùa, mọi bổ sung,
  ngày hiệu lực và ánh xạ ID đã kiểm chứng từng đội. Trang chuyển nhượng
  và đội hình hiện tại chỉ là đầu mối tra cứu.

| Giải | Đăng ký hoặc danh mục | Bổ sung hoặc giới hạn |
|---|---|---|
| Premier League | [2025/26](https://www.premierleague.com/en/news/4407896), [2026/27](https://www.premierleague.com/en/news/4706139/consulta-todos-los-planteles-de-la-premier-league-202627/) | [Cập nhật 05/02/2026](https://www.premierleague.com/en/news/4580687/202526-premier-league-squad-lists). Chưa đối chiếu ID và mọi thay đổi của hai mùa. |
| La Liga | [Danh mục CLB](https://www.laliga.com/laliga-easports/clubes) | [Biến động cầu thủ](https://www.laliga.com/fichajes/laliga-easports?page=1) |
| Serie A | [Ví dụ đội hình Inter](https://en.legaseriea.it/team/inter/squad) | [Chuyển nhượng](https://en.legaseriea.it/serie-a/calciomercato) |
| Bundesliga | [Danh mục cầu thủ](https://www.bundesliga.com/en/bundesliga/player) | [Cập nhật hè 2026](https://www.bundesliga.com/en/bundesliga/news/official-bundesliga-transfer-centre-summer-2026-37051) |
| Ligue 1 | Chưa xác minh danh sách đăng ký toàn giải | [Tổng hợp hè 2026](https://ligue1.com/fr/articles/l1_article_5800-bilan-du-mercato-d-ete-en-chiffres), [cập nhật mùa đông](https://ligue1.com/fr/articles/l1_article_6221-tous-les-mouvements-du-mercato-d-hiver-ligue-1-2026-2027) |

**Kiểm thử T133–T144** · Maven verify trên JDK 21 và PostgreSQL 19.0 đạt
65 kiểm thử đơn vị, 39 tích hợp. Đã thử schema trống và nâng cấp từ V11,
tranh lượt cuối, tiếp quản sau hết hạn và mất quyền. Mẫu active-batch.sql
không có trong JAR. Flyway vẫn cảnh báo đã xác minh tới PostgreSQL 18.

## Kết quả trước chuyển nguồn ngày 28/12/2026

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

## T166 và T169 ngày 30/12/2026

Coverage thật trên DB riêng hly001probe, kết thúc 2026-12-30T06:48:12.883443286Z.
Tệp cục bộ `backend/target/reports/coverage-1991a198-1a07-4878-b57a-6d5a33f34c34.json`
ghi batch `e89e4910-f94e-478b-a16b-9d2f012e9864`, passed=false, mã thoát 1
(COVERAGE_INCOMPLETE). Ngân sách 24 giờ tăng từ 50 lên 52 lượt đã dùng,
hạn mức còn lại giảm từ 7 xuống 5 lúc 06:48:12 UTC. Giữ nguyên dự phòng.

| Giải | ID Highlightly | 2026 hiện tại | 2025 liền trước |
| --- | ---: | --- | --- |
| Premier League | 33973 | QUOTA | QUOTA |
| La Liga | 119924 | QUOTA | QUOTA |
| Serie A | 115669 | QUOTA | QUOTA |
| Bundesliga | 67162 | UNVERIFIED_SEASON | UNVERIFIED_SEASON |
| Ligue 1 | 52695 | QUOTA | QUOTA |

Cả 50 mục đều NOT_CHECKED. Cặp mùa Bundesliga bị chặn chung vì chưa xác minh
ngày kết thúc 2026/27. Chưa có căn cứ kết luận thiếu dữ liệu mùa 2025.
Cần xác minh biên, chuẩn bị bằng chứng đăng ký từng đội, đợi đủ hạn mức
và chạy lại theo [quickstart](quickstart.md#chế-độ-real-trên-docker).
Chưa xác nhận ID trận, bốn số sút trực tiếp, bảng, hồ sơ và lịch trước/sau
mô phỏng. Không lấy kết quả probe hay mẫu giả lập thay thế.

Không kích hoạt. DB kiểm tra vẫn có 0 publication và 0 provider_batch công khai.
T062, T066, T120, T166 và T169 còn mở. [Hồi quy](highlightly-regression.md)
tách riêng với nghiệm thu người dùng T067/T121. Chưa kết luận SC-001–006.

### Kiểm tra lại T166 ngày 30/12/2026 lúc 23:06 giờ Việt Nam

Đã xác minh Bundesliga 2026/27 từ 28/08/2026 đến 31/05/2027 theo
[lịch DFL, trang 1 và 15](https://media.dfl.de/sites/3/2026/07/EN_eFyJmg6k_Bundesliga_Fixture-List_2026_27.pdf#page=15).
Ngày 31/05 là lượt về giữa Bundesliga và 2. Bundesliga. Trận 01/06 thuộc
2. Bundesliga và 3. Liga. Đã cập nhật biên mùa, giữ nguyên khoảng ngày
chưa được xác nhận. Đối chiếu ngoại tuyến thấy 10 cặp trong danh mục giải
đã lưu. Số trang theo totalCount của mẫu là 38 ở giới hạn 100 trận/trang.
Đó là ước tính chi phí đọc lịch, không phải bằng chứng đã tải đủ trang.

Vì danh mục thay đổi, dùng batch mới `ed52caa3-7460-4afd-8868-7723f3327a9a`
trên DB thăm dò `hly001probe`. Cả hai lần đều trả mã 1, passed=false,
50 mục NOT_CHECKED và chưa tiêu thụ báo cáo để kích hoạt.

| Thời điểm UTC | runId | Lý do dừng |
| --- | --- | --- |
| 16:03:59 | `f7fa6e62-90fd-4cd5-afdb-4201b60dd3be` | QUOTA cho cả 10 cặp, đã đến dự phòng |
| 16:06:13 | `7cef0fb1-0fb5-42c8-801b-2bca4ea39770` | REGISTRATION_INCOMPLETE trước khi gọi nguồn |

| Giải | ID | 2026/27 | 2025/26 |
| --- | ---: | --- | --- |
| Premier League | 33973 | REGISTRATION_REQUIRED | REGISTRATION_REQUIRED |
| La Liga | 119924 | REGISTRATION_REQUIRED | REGISTRATION_REQUIRED |
| Serie A | 115669 | REGISTRATION_REQUIRED | REGISTRATION_REQUIRED |
| Bundesliga | 67162 | REGISTRATION_REQUIRED | REGISTRATION_REQUIRED |
| Ligue 1 | 52695 | REGISTRATION_REQUIRED | REGISTRATION_REQUIRED |

Kiểm tra trước và sau trên PostgreSQL cho cùng used=52, remaining=5,
observed_at=2026-12-30T06:48:12.835788Z. Không dùng thêm lượt. Mốc quan sát
hết hiệu lực sau 24 giờ, chưa có xác nhận nhà cung cấp cấp lại lượt lúc đó.
DB thăm dò có 0 publication, 0 provider_batch công khai. Giữ batch OPEN
để kiểm tra lại trên cùng DB. Báo cáo cục bộ ở `backend/target/reports/coverage-<runId>.json`.

**T166 và T169 còn mở.** Cần danh sách đăng ký và các bổ sung có ánh xạ
ID cho từng cặp theo [hợp đồng](contracts/highlightly.md), xác minh lại
tổng sút trực tiếp, hồ sơ và toàn bộ lịch, bảng khi đủ lượt. Không dùng
batch thăm dò để chuyển Real. Chưa có volume bản sao `hly001rehearsal_pg19`.
Chưa kích hoạt hay chạy đối chiếu trước/sau mô phỏng trên dữ liệu thật.

### T166 và T169 lúc 23:14 ngày 30/12/2026 giờ Việt Nam

Đã tiếp tục batch OPEN `ed52caa3-7460-4afd-8868-7723f3327a9a` trên
`hly001probe`. Cả hai lần đều thoát mã 1, passed=false, REGISTRATION_INCOMPLETE.

| Giờ UTC | runId | Lượt có thể dùng sau dự phòng |
| --- | --- | ---: |
| 16:13:18 | `56c3e3d5-f23a-4749-97e1-69a75a25db77` | 0 |
| 16:14:19 | `67ab1ae1-b1a7-4113-a3b1-c97ad87f94ba` | 43 |

Lúc 16:14:15 UTC đã cập nhật mốc quan sát trên DB thăm dò theo dashboard
do người vận hành xác nhận, đã dùng 2/100, còn 98. Chưa rõ múi giờ cấp lại.
Không có header mới. DB vẫn ghi 52 lượt trong 24 giờ, trần cục bộ 100,
nên còn min(98, 100 − 52) − 5 = 43 lượt có thể dùng. Hai lần này dùng 0 lượt.

Kết quả từng cặp giống bảng 23:06 ở trên. Cả hai mùa của 33973, 119924,
115669, 67162 và 52695 đều REGISTRATION_REQUIRED. Tất cả 50 mục NOT_CHECKED.
Chưa có chuỗi thông báo đăng ký và bổ sung với ID đã xác minh. Không dùng
danh sách chuyển nhượng hay số áo thay thế. Chưa đạt T166 và chưa được
kích hoạt T169. DB thăm dò giữ 0 publication và 0 provider_batch công khai.
Kiểm thử chọn lọc đạt 55 ca đơn vị và 3 ca PostgreSQL 19 trong `backend/target/quota166.log`.

### Bản sao Real ngày 31/12/2026 · T183, T182, T166 và T169

**T183 đã chuẩn bị bản sao.** Khi không có container chạy trên `football_pg19`,
gắn nguồn chỉ đọc, sao chép ngoại tuyến sang volume mới `hly001rehearsal_pg19`
và so sánh toàn bộ tệp trước khi khởi động. Dùng project `hly001rehearsal`.
Chỉ nâng cấp bản sao từ V9 lên V16, tắt nhập và chuyển nguồn. DB football
schema public có 0 giải, đội, trận, cầu thủ, publication và provider_batch.
Không có ID hay ánh xạ cũ cần ghép. V9 chưa có bảng tài khoản, sau migration
có 0 tài khoản, 0 đội lưu và 0 trận lưu. Không thể suy ra kết quả chuyển
mục yêu thích thực tế từ bản sao trống.

Đối chiếu bản ghi request_budget sao chép từ hly001probe trước khi dừng DB
thăm dò. Đây là ảnh tại một thời điểm. Chỉ dùng một DB để kiểm tra với cùng
khóa và đối chiếu lại nếu phát sinh lượt ở nơi khác. Tại 01:21:32 giờ Việt Nam,
2 lượt trong 24 giờ, trần cục bộ 100, mốc nhà cung cấp còn 98 lúc
2026-12-30T16:14:15Z, dự phòng 5, tối đa 93 lượt có thể dùng. Không có
header mới. Toàn bộ bản ghi hạn mức giống nhau trước và sau lần chạy.

**T166 dừng trước khi gọi API.** Lần đầu trên bản sao tạo batch OPEN
`286c3228-e8c1-4cf1-80aa-d03e62f9888e`, runId
`d7e111bd-c270-47ca-9af5-ca62ce187d80`, checkedAt 2026-12-30T18:21:32Z.
Báo cáo cục bộ `backend/target/reports/coverage-d7e111bd-c270-47ca-9af5-ca62ce187d80.json`
ghi REGISTRATION_INCOMPLETE, passed=false, mã thoát 1, 50 mục NOT_CHECKED.

| Giải | ID | 2025/26 | 2026/27 |
| --- | ---: | --- | --- |
| Premier League | 33973 | REGISTRATION_REQUIRED | REGISTRATION_REQUIRED |
| La Liga | 119924 | REGISTRATION_REQUIRED | REGISTRATION_REQUIRED |
| Serie A | 115669 | REGISTRATION_REQUIRED | REGISTRATION_REQUIRED |
| Bundesliga | 67162 | REGISTRATION_REQUIRED | REGISTRATION_REQUIRED |
| Ligue 1 | 52695 | REGISTRATION_REQUIRED | REGISTRATION_REQUIRED |

**T182 còn thiếu 10 tệp.** [Danh sách Premier League](https://www.premierleague.com/en/news/4706139/consulta-todos-los-planteles-de-la-premier-league-202627/),
[danh mục Bundesliga](https://www.bundesliga.com/en/bundesliga/player),
[biến động La Liga](https://www.laliga.com/fichajes/laliga-easports),
[tin chuyển nhượng Ligue 1](https://ligue1.com/en/articles/l1_article_6221-tous-les-mouvements-du-mercato-d-hiver-ligue-1-2026-2027)
và các đầu mối Serie A tại T144 chưa cho phép đối chiếu đủ mọi đợt đăng ký
và ID Highlightly của từng đội. Không dùng tên để ghép. Khi đã xác minh
đủ tệp trong `backend/target/reports/registrations/`, tiếp tục batch trên
chính bản sao với runId mới theo [quickstart](quickstart.md#chế-độ-real-trên-docker).

**T169 chưa chạy.** Báo cáo chưa tiêu thụ, không có đợt ACTIVE hay publication mới.
PowerShell từ chối cả khi thử truyền mã 0 với báo cáo này. Bộ kiểm tra giả lập
đạt 15/15. Đã dừng cả hai DB thử và giữ volume. Không chuyển nguồn phục vụ,
không thay đổi Demo hay Free. Chưa có bằng chứng kết luận SC-001–006.

### Khảo sát trực tiếp ngày 31/12/2026 lúc 01:25:43 giờ Việt Nam

Theo yêu cầu kiểm tra bằng khóa đã cấu hình, chạy backend probe với
`--discovery` trên bản sao sau khi kiểm tra đầu vào T166. Kết quả
`SAMPLE_COMPLETE` tại `backend/target/reports/discovery-dec31/probe-report.json`.
Mỗi hàng là trận kết thúc thứ ba trên trang lấy mẫu. Cột đội ghi ID,
số cú sút trúng đích và số ID cầu thủ phân biệt trong đội hình trận, tính cả dự bị.

| Giải | Mùa | Trận | Sự kiện | Nhà | Khách | ID hồ sơ |
| --- | --- | ---: | ---: | --- | --- | ---: |
| Premier League | 2026/27 | 1325434135 | 14 | 39079 / 6 / 20 | 31420 / 6 / 19 | 24627841 |
| Premier League | 2025/26 | 1173824230 | 21 | 635630 / 6 / 20 | 42483 / 3 / 20 | 19178635 |
| La Liga | 2026/27 | 1336471605 | 22 | 467132 / 9 / 23 | 456920 / 7 / 21 | 21855743 |
| La Liga | 2025/26 | 1183908580 | 18 | 461175 / 8 / 21 | 452665 / 2 / 23 | 82024824 |
| Serie A | 2026/27 | 1319235451 | 14 | 416923 / 4 / 22 | 445857 / 0 / 25 | 32760917 |
| Serie A | 2025/26 | 1172882173 | 17 | 416923 / 3 / 26 | 417774 / 10 / 25 | 6756358 |
| Bundesliga | 2026/27 | 1340513004 | 18 | 158219 / 3 / 20 | 144603 / 3 / 20 | 4174240 |
| Bundesliga | 2025/26 | 1181709596 | 18 | 155666 / 9 / 20 | 145454 / 1 / 19 | 7388766 |
| Ligue 1 | 2026/27 | 1321427627 | 17 | 92692 / 5 / 19 | 1105382 / 2 / 19 | 202692 |
| Ligue 1 | 2025/26 | 1181191337 | 19 | 81629 / 7 / 20 | 78225 / 8 / 19 | 60223492 |

Trong 10/10 trận, hai bên đều thiếu tổng sút trực tiếp theo trường quy định
ở cả chi tiết trận và endpoint thống kê riêng. Từng hồ sơ trả đúng ID và có
tên. Ví dụ ID 24627841 có dòng Fulham FC mùa 26/27, 14 lần ra sân và 0 bàn.
Chưa xác minh bí danh và chuỗi đăng ký từng đội. [Đội hình trận](https://highlightly.net/football-api/documentation/lineups/)
chỉ cung cấp ứng viên. Giữ player và roster ở NOT_CHECKED, shots ở MISSING.

Lần khảo sát dùng 60 lượt. Lúc 18:25:43 UTC ngày 30/12, DB ghi 62 lượt
trong 24 giờ, còn 38 theo hạn mức đã quan sát, có thể dùng 33 sau dự phòng.
Đã đối chiếu và đồng bộ bản ghi hạn mức về DB thăm dò, dừng hai DB.
Vẫn có 0 publication và 0 provider_batch trong public của bản sao.
T166, T169 và T182 còn mở. Kiểm thử chọn lọc ngoại tuyến đạt 54 ca đơn vị
trong `discovery-unit.log` và HighlightlyPlayerIT trong `check-discovery.log`.

## T184–T186 · 01/01/2027 · FR-007 và FR-010

T185 thay điều kiện bắt buộc T182 khi không có tệp. Chưa xác minh danh sách đăng ký đầy đủ.
V24 đã chạy trên bản sao. Batch mới `b2b56be0-252d-47e8-88a1-95fad33f6e76` còn OPEN.
Lần đầu `b284a024-7565-48ab-89f0-a3399118aa13` ghi nhận hậu tố mùa trên bảng,
khác nhãn CLB và chạm dự phòng. Đã sửa và chạy lại bằng cache, không phát sinh lượt mới.
Báo cáo `backend/target/reports/coverage-5a866694-c239-422a-b6d8-3e50391448ac.json`
lúc 12:49:48 UTC ghi 13/50 mục PASS, 2/10 cặp đủ cả năm mục. Tổng sút hai bên
đều null trên ba trận đã kiểm tra. Cột cuối là ID cầu thủ, số lần ra sân và bàn thắng.

| Giải và mùa | ID trận | Trúng đích nhà / khách | Đội hình | Hồ sơ |
|---|---|---|---|---|
| Premier League 2026/27 | 1325469877 | 1 / 13 | MATCH, 40 cầu thủ | 3078313, 18, 3 |
| Premier League 2025/26 | 1173825932 | 9 / 3 | MATCH, 40 cầu thủ | 65897937, 32, 0 |
| La Liga 2026/27 | 1336491178 | 4 / 4 | QUOTA | QUOTA |

La Liga 2025/26 cùng hai mùa của Serie A, Bundesliga và Ligue 1 chưa kiểm tra
đủ do QUOTA. DB ghi 65 lượt trong 24 giờ, nhà cung cấp báo còn 5, dự phòng 5.
T166 vẫn mở, mã thoát 1. Sau khi ngân sách cho phép, tiếp tục đúng batch V24
với runId mới theo quickstart, không dùng lại batch trước V24. T169 chưa chạy.
Bản sao đã dừng, public có 0 publication và 0 provider_batch. Không kích hoạt.

Kiểm thử ngoại tuyến sau sửa đạt 56 ca đơn vị và 5 ca tích hợp PostgreSQL
(`final184.log`), 19 ca PowerShell, 36 ca frontend và 15 ca Playwright trên
Demo cách ly. Lần chạy rộng trước khi sửa nhãn đạt 91 ca đơn vị và 3 ca tích hợp,
bỏ qua một ca PushSmokeTest. Không dùng các số này thay bằng chứng SC hoặc T166.

### Kiểm tra lại T166 ngày 02/01/2027

Đã giữ vị trí từ đội hình khi hồ sơ thiếu vị trí, lưu thống kê riêng của
cả hai cầu thủ xác minh bí danh và đối chiếu ID đá chính trước khi kích hoạt.
Maven verify chọn lọc đạt 56 ca đơn vị và 7 ca tích hợp, không bỏ qua ca nào
(`backend/target/quota-resume.log`).

Tiếp tục batch OPEN `b2b56be0-252d-47e8-88a1-95fad33f6e76` trên bản sao,
runId `48e05de5-0b55-402b-ac2b-a6b1c9242d59` lúc 08:37:18 giờ Việt Nam.
Dữ liệu lưu từ 01/01 vẫn cho 13/50 mục PASS. Hai mùa Premier League đủ
5/5 mỗi mùa. Mẫu 2025/26 hiện chọn ID 2555224, đội 41632, 18 lần ra sân,
0 bàn. La Liga 2026/27 đạt lịch, bảng và chi tiết. Tám cặp chưa đủ bằng chứng.

Mã thoát 1, QUOTA. Không phát sinh lượt mới, DB ghi 65 lượt trong 24 giờ,
0 lượt hôm nay, còn 5 lượt dự phòng. Giới hạn đã quan sát hết hiệu lực
lúc 19:45:48 ngày 02/01 giờ Việt Nam. Kiểm tra lại ngân sách khi tiếp tục
với runId mới, lấy lại dữ liệu hết hạn. Giữ T166 và T169 mở. Đã dừng DB
bản sao với 0 publication và 0 provider_batch ở public.
