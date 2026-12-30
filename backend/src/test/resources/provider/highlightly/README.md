# Mẫu Highlightly BASIC ngày 29/12/2026

Trích từ phản hồi GET của soccer.highlightly.net trong backend/target/highlightly-check. Không giữ yêu cầu hoặc header.

- matches.json ghép 10 phần tử /matches/{id} theo ID 1172885577, 1173825932, 1183910282, 1315143843, 1315150651, 1319237153, 1321431882, 1325438390, 1336548195, 1340512153. Mỗi trận giữ một sự kiện và các chỉ số sút. Thiếu tổng sút trực tiếp. Không cộng các nhóm cho trận 1319237153.
- standings.json là dòng đầu /standings giải 33973 mùa 2025.
- player.json lấy hai dòng Premier League đầu từ /players/177254/statistics. Thiếu liên kết ID CLB, vị trí và bằng chứng đăng ký.
- Các trang giả, lỗi mạng, hạn mức và active-batch.sql là tình huống tự tạo, không dùng để nghiệm thu nguồn thật.

## Cách đọc bộ thử T150–T161

- HighlightlyDetailIT đảo thứ tự hai đội trong phần thống kê. Trận 1319237153 có 11 và 3 cú sút trúng đích. Trận 1325438390 có 4 cho mỗi đội. Phút 45+2, bàn bị hủy và tổng 14 là biến thể kiểm thử.
- HighlightlyStandingsIT tạo các bảng 18 và 20 đội, nhóm A/B và án trừ điểm từ một dòng mẫu. Các bảng đó không phải thứ hạng thật.
- HighlightlyPlayerIT dùng hai dòng thật của 177254 để kiểm tra việc chọn mùa. Alex, các liên kết ID và thông báo đăng ký tại example.org là dữ liệu giả.

Bằng chứng đầu vào của PlayerImporter.Highlightly.refresh gồm leagueId, year, through (UTC) và teams. Mỗi đội ghi teamId của Highlightly, league, club, aliasEvidence và noticeCount đối chiếu với danh sách đợt đăng ký của ban tổ chức. Trong notices, index 0 là danh sách đầu mùa. Các index liên tiếp là bổ sung. Mỗi đợt ghi url, effective, fetchedAt và players với sourceId, id Highlightly và evidence xác minh liên kết. Tìm kiếm và đội hình trận chỉ trả ứng viên. Không dùng tên hoặc CLB hiện tại để tạo liên kết.

Khi hết lượt, chạy lại với cùng phạm vi và bằng chứng. Thay thế bằng chứng hoặc đổi thế hệ danh mục làm mất hiệu lực của tiến độ trước đó.
