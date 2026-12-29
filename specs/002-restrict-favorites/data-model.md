# Phase 1 — Mô hình dữ liệu và giao dịch

## Phạm vi

Thêm Flyway V10 sau V9, không sửa migration cũ. Dùng bảng không gắn cứng schema
trong nguồn dữ liệu hiện hành. Demo ở football_demo.public, Free ở football.free_archive,
Real ở football.public theo Compose mặc định. Mỗi phạm vi có tài khoản, phiên,
khóa ký và mục riêng. Không nhập lựa chọn chưa rõ chủ, không ghép theo email giữa mode.
Mọi thời điểm lưu theo UTC. Không đặt mật khẩu hoặc token gốc trong bảng.

| Bảng mới | Khóa và trường chính | Quy tắc |
|---|---|---|
| user_account | id UUID, email_key duy nhất, password_hash, verified_at, created_at | Chuẩn hóa email bằng bỏ khoảng trắng hai đầu và chữ thường, không xóa dấu cộng hoặc dấu chấm. password_hash và verified_at cùng rỗng khi chờ, cùng được đặt khi xác minh. Hạn chờ tính từ created_at |
| login_session | sid UUID, account_id, view_id UUID, issued_at, expires_at, revoked_at | Một dòng mỗi lần đăng nhập, view_id chỉ chống ghi nhầm phiên, không dùng để xác thực |
| mail_challenge | id UUID, account_id, purpose, job_id UUID, attempt_no, token_hash duy nhất, expires_at, consumed_at, invalidated_at, state | VERIFY hoặc RESET. Một mã ACTIVE mỗi tài khoản và mục đích qua chỉ mục duy nhất có điều kiện |
| mail_job | id UUID, account_id, purpose, state, attempts, next_try_at, lease_until, generation | Chỉ lưu ý định gửi. Chỉ mục theo trạng thái và lần thử, gộp việc trùng đang chờ |
| auth_limit | scope, key_hash, window_start, count | Khóa ghép theo phạm vi, khóa giới hạn và cửa sổ, tăng nguyên tử, xóa sau cửa sổ |
| favorite_team | account_id, team_id BIGINT, created_at | Khóa chính ghép, tham chiếu team.id |
| favorite_fixture | account_id, fixture_id BIGINT, created_at | Khóa chính ghép, tham chiếu fixture.id |

Mọi account_id tham chiếu user_account. Thêm chỉ mục phiên theo tài khoản và hạn,
mã theo tài khoản và mục đích. Không xóa dây chuyền lựa chọn khi nhập lại bóng đá.
Giữ ID nội bộ theo cặp provider và external_id hiện có. Không lưu bản sao tỷ số.
Dọn phiên và mã đã hết hiệu lực, việc đã hoàn tất sau 24 giờ. Không xóa yêu thích
khi đăng xuất, đổi mật khẩu hay đổi ngày thi đấu.

Mỗi mail_challenge tham chiếu mail_job cùng chủ và mục đích bằng khóa ngoại ghép
(job_id, account_id, purpose). Duy nhất (job_id, attempt_no). mail_job.generation
lấy từ dãy tăng của DB khi tạo việc dưới khóa tài khoản. Không dùng lại generation.
attempt_no lấy từ attempts sau mỗi lần nhận việc. Chỉ một việc chưa kết thúc
cho mỗi chủ và mục đích. Trạng thái việc QUEUED → LEASED → SENT, RETRY, FAILED
hoặc CANCELLED. RETRY quay lại LEASED. Mã PENDING → ACTIVE → CONSUMED, hoặc
PENDING/ACTIVE → INVALIDATED. Luôn kiểm tra expires_at khi sử dụng.
Dọn mã trước việc, giữ việc nếu còn mã tham chiếu.

## Vòng đời

1. Tạo tài khoản chờ chỉ từ email và việc VERIFY cùng giao dịch. Khi trùng, không
   ghi đè thông tin. Chỉ gửi lại theo yêu cầu cho tài khoản chờ còn hạn. Sau 48 giờ
   khóa và xóa đăng ký chờ cùng mã và việc liên quan khi dọn hoặc trước đăng ký lại.
   Lần mới có UUID riêng. VERIFY hết hạn sớm hơn giữa hạn mã và hạn chờ.
2. Mỗi lần nhận việc tăng attempts nguyên tử, cấp lease và tạo mã PENDING mới.
   Không giữ khóa DB trong khi gửi SMTP. Sau SMTP chấp nhận, khóa theo thứ tự
   tài khoản → việc → mã. Chỉ kích hoạt nếu việc còn LEASED, lease còn hạn,
   attempt_no khớp attempts, generation mới nhất cùng chủ và mục đích, mã chưa
   hết hạn và tài khoản còn đủ điều kiện. Trong cùng giao dịch vô hiệu mã cũ,
   kích hoạt mã mới và đánh dấu SENT. Phản hồi muộn không được thay thế mã mới.
   Lỗi gửi hoặc mất lease chỉ vô hiệu mã PENDING của lượt đó. Giữ mã ACTIVE trước
   còn hạn. Thử lại sau 1, 5 và 15 phút rồi FAILED. Nếu dừng sau gửi trước commit,
   chỉ phát lại bằng mã mới. Mã chưa kích hoạt không cấp quyền, cho phép thử lại
   hoặc xin liên kết mới. Không bảo đảm mỗi thư đến đúng một lần.
3. Xác minh khóa theo cùng thứ tự, kiểm tra chủ, mục đích, trạng thái và hạn.
   Ghi hash mật khẩu do chủ email vừa chọn, verified_at, tiêu thụ mã và hủy mọi
   việc VERIFY còn chờ trong cùng giao dịch. Đăng nhập sau xác minh mới được
   tạo phiên. Kiểm tra lại hash hiện hành trước khi cấp phiên nếu vừa đổi mật khẩu.
4. Đăng xuất thu hồi phiên hiện tại. Đặt lại mật khẩu khóa tài khoản → việc → mã,
   đổi hash, tiêu thụ mã, hủy mã RESET và việc cũ còn chờ, thu hồi tất cả phiên
   trong một giao dịch. Hai lần dùng cùng mã chỉ một lần thành công.
5. Mọi thao tác ghi riêng khóa dòng tài khoản trước dòng phiên theo cùng thứ tự.
   Kiểm tra lại sid, chủ, view_id, hạn và thu hồi ngay trong giao dịch. Ghi riêng
   từng mục, tăng hay giảm số dòng đúng một lần, chỉ báo thành công sau commit.
   Khóa theo tài khoản tuần tự hóa hai thao tác đối nghịch kể cả khi chưa có dòng.
   Phản hồi cũ bị loại khi giao diện đã chuyển phiên.

## Danh sách theo ngày

Dùng ScheduleRepository với khoảng từ đầu ngày đến trước đầu ngày kế tiếp theo tz,
hoặc scheduled_date khi chưa có kickoff_at. Chọn trận được lưu trực tiếp **hoặc**
có đội nhà hay đội khách đã lưu bằng EXISTS theo chủ. Cờ lưu trận chỉ phản ánh
favorite_fixture. Nếu bỏ lưu trận nhưng còn đội yêu thích, trận vẫn hiện một lần.
Nếu đổi ngày, liên kết vẫn giữ và truy vấn ngày mới trả về trận. Kiểm tra phạm vi
công bố trước khi trả dữ liệu. Không coi nguồn lỗi là danh sách trống.
