# Football Livescore & Predictions

A Vietnamese-language web app for following football across the Premier League, La Liga, Serie A, Bundesliga, and Ligue 1. Browse fixtures by date in Vietnam time, open a match to see its score, events, and statistics, or explore league standings, teams, and players.

The current release focuses on match tracking. You can replay scripted match scenarios to see how the score changes, including what happens when a goal is overturned. Simulations run separately from recorded results and do not generate predictions.

## Accounts and favorites

Schedules, results and profiles remain public. Choose **Yêu thích** to register, open the verification email, set a password and sign in. Choose **Lưu đội** or **Lưu trận** again to confirm a selection. Open [Favorites](http://localhost:3000/favorites?date=2026-12-28) to see both saved matches and matches involving a saved team. The list refreshes on sign-in, navigation and reload. Simulated matches cannot be saved.

Local mail goes to [Mailpit](http://127.0.0.1:8025). Use disposable addresses exclusively. A password reset revokes all sessions for that account and preserves its saved items. Demo, Free and Real keep separate credentials and keys.

**Release blocked.** The [002 acceptance report](specs/002-restrict-favorites/acceptance.md) tracks staging verification and the ten-person usability trial. Review the [deployment guide](specs/002-restrict-favorites/quickstart.md) before applying migrations to any existing database. The production overlay requires pre-provisioned database roles, an external volume, HTTPS, signing keys and SES SMTP secrets.

## Run the demo

### Demo cá nhân trên Windows

Mở Docker Desktop, chuẩn bị `.env` theo bước 1 và 2 bên dưới. Từ gốc dự án chạy
` .\scripts\demo.ps1 ` trong PowerShell. Script dùng riêng `compose.yaml`,
project `football-personal` và volume `football_personal_pg19`. Dữ liệu và tài khoản
ở volume cũ không được sao chép. Chọn một cách khởi động vì hai cách dùng cùng cổng.

1. Mở [lịch mẫu](http://localhost:3000/?date=2026-12-28), xem chi tiết trận và [mô phỏng](http://localhost:3000/simulations).
2. Đăng ký bằng email thử, mở [Mailpit](http://127.0.0.1:8025) để xác thực, đăng nhập và lưu đội hoặc trận. Kiểm tra [Yêu thích](http://localhost:3000/favorites?date=2026-12-28).
3. Mở [Cài đặt](http://localhost:3000/settings) và [Thông báo](http://localhost:3000/notifications). Mô phỏng không phát tin. Web Push tùy chọn cần [khóa VAPID và PUSH_ENABLED=true](specs/003-add-notification-settings/quickstart.md), sau đó chạy `.\scripts\demo.ps1 push`.

Dùng `.\scripts\demo.ps1 ps` để xem trạng thái, `.\scripts\demo.ps1 logs` để xem nhật ký và `.\scripts\demo.ps1 down` để dừng, giữ lại dữ liệu. Dừng demo cá nhân trước khi chuyển chế độ.

### Standard Compose project

Use Docker with Compose v2 supporting !override and !reset. Keep loopback ports 3000 and 8025 available. The demo uses sample data and requires no API key. Run the following PowerShell commands from the repository root.

1. Create the local configuration if it does not already exist.

   ```powershell
   if (-not (Test-Path -LiteralPath .env)) {
       Copy-Item -LiteralPath .env.example -Destination .env
   }
   ```

2. Open `.env`, set a non-empty `POSTGRES_PASSWORD`, and keep `POSTGRES_DB=football`. If you already have a PostgreSQL volume, use its existing credentials. Keep `.env` out of version control.

3. Build and start the services.

   ```powershell
   docker compose up -d --build --wait
   docker compose ps
   ```

4. Open the [sample fixtures for December 28, 2026](http://localhost:3000/?date=2026-12-28). The sample dataset covers specific dates, so today's schedule may be empty. Try [match simulations](http://localhost:3000/simulations) to watch a scenario unfold.

To stop the services and keep the database, run `docker compose down`.

## How it works

The browser connects to Next.js on [localhost:3000](http://localhost:3000). Next.js forwards requests under `/api/v1` to Spring Boot at `backend:8080` on the Docker network. Spring Boot reads from PostgreSQL 19 and applies Flyway migrations at startup. The development stack publishes the web app on loopback port 3000 and the Mailpit inbox on loopback port 8025.

| Directory | Contents |
| --- | --- |
| [frontend/](frontend/) | Next.js 16 and React 19 pages, components, and browser tests |
| [backend/](backend/) | Spring Boot REST API, data imports, migrations, and Java tests |
| [db/init/](db/init/) | PostgreSQL initialization scripts for a new volume |
| [specs/001-track-football/](specs/001-track-football/) | [Feature specification](specs/001-track-football/spec.md), [API contract](specs/001-track-football/contracts/api.md), and [data model](specs/001-track-football/data-model.md) |

## Choose a data source

| Mode | Data | PostgreSQL location |
| --- | --- | --- |
| Demo (default) | Bundled sample fixtures with external sync disabled | `football_demo` database |
| Free | Cached API-Football snapshots for 2023/24 and 2024/25 | `football` database, `free_archive` schema |
| Real | Highlightly data for the current and previous seasons, subject to provider access | `football` database, `public` schema |

Stop the current stack with `docker compose down` before switching modes. Keep the `football_pg19` volume. To return to Demo, repeat the demo startup command.

### Historical data (Free)

Add `API_FOOTBALL_KEY` to the root `.env` for the download. Skip the first command if you already have a populated `.football-free/` cache.

```powershell
docker compose -f compose.yaml -f compose.free.yaml run --rm --no-deps download
docker compose -f compose.yaml -f compose.free.yaml up -d --build --wait
```

Open [August 17, 2024](http://localhost:3000/?date=2024-08-17) or [August 12, 2023](http://localhost:3000/?date=2023-08-12). Events and statistics are available for selected matches only. Check `.football-free/access.json` for download status. If the daily quota runs out, rerun the download after it resets, then restart the backend to import the new files.

```powershell
docker compose -f compose.yaml -f compose.free.yaml restart backend
```

### Provider sync (Real)

Set `HIGHLIGHTLY_API_KEY` in the root `.env` for the backend only. Free still uses the API-Football archive. Real sync defaults to disabled. Follow the [PowerShell instructions](specs/001-track-football/quickstart.md#chế-độ-real-trên-docker) on a restored Real database copy. Check `remaining` in `backend/target/reports/coverage-report.json` and keep five requests in reserve. Resume an open batch with its `batchId` and a new run UUID. Activate only after all 50 checks pass within their validity windows. Keep the batch ID for rollback. On the isolated rehearsal copy, set `REAL_SYNC_ENABLED=true` only after activation. The production overlay disables ingestion and the production web role has read-only access to football data.

## Local development

Install JDK 21, Node.js 24.15 or later within the 24.x series, npm, and Docker Compose. Prepare `.env` as described above and stop the Docker demo to free port 3000.

For a host JVM, set `JWT_PRIVATE_KEY_PATH` and `JWT_PUBLIC_KEY_PATH` to a separate local RSA pair outside the repository (PKCS#8 private PEM and X.509 public PEM). Set `SPRING_MAIL_HOST` and `SPRING_MAIL_PORT` to a local test SMTP sink reachable from the host. The full Docker demo handles these dependencies automatically.

In one PowerShell terminal, start PostgreSQL and run the API with demo data.

```powershell
docker compose -f compose.yaml -f compose.local.yaml up -d --wait db
Set-Location backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,demo"
```

In a second terminal, start from the repository root.

```powershell
Set-Location frontend
npm ci
npm run dev
```

The development server forwards API requests to `localhost:8080`. If PostgreSQL port 5432 is busy, set `POSTGRES_PORT` in `.env` before starting the database and API.

## Tests

Run these commands from the indicated directories. Keep Docker running for backend integration tests.

| Check | Directory | Command |
| --- | --- | --- |
| Backend unit and integration tests | `backend/` | `.\mvnw.cmd verify` |
| Archive downloader | Repository root | `node --test backend/free.test.mjs` |
| Frontend unit tests | `frontend/` | `npm run test:unit` |
| Production frontend build | `frontend/` | `npm run build` |

Run browser tests against the [isolated fav002test Demo](specs/002-restrict-favorites/quickstart.md) because the tests create accounts and send mail to Mailpit. Run the following from `frontend/` after `npm ci`. The `E2E_DOCKER` flag tells Playwright to reuse the server on port 3000.

```powershell
npx playwright install chromium
$env:E2E_DOCKER = '1'
try {
    npm run test:e2e -- --workers=1
} finally {
    Remove-Item Env:E2E_DOCKER
}
```

## Troubleshooting

- **The app starts but leagues are missing.** Check [service health and active mode](http://localhost:3000/api/v1/health), then [the league catalog](http://localhost:3000/api/v1/leagues). Health can pass while the catalog still returns HTTP 503 during import.
- **A container fails to start.** Run `docker compose logs --tail 100` and check the database credentials and port availability. PostgreSQL runs `db/init/` only when it initializes an empty volume.

See the [Vietnamese verification guide](specs/001-track-football/quickstart.md) for additional setup commands and manual test scenarios.


## Thông báo và Cài đặt

Mọi người có thể mở /settings, chọn Sáng (mặc định) hoặc Tối và bật/tắt đẩy cho trình duyệt hiện tại. Phông Be Vietnam Pro và Noto Sans được đóng gói cục bộ. Khách bật đẩy chọn giờ Việt Nam cho bản tin kết quả, tối đa một lần mỗi ngày. Thành viên nhận diễn biến liên quan đến trận, đội hoặc giải yêu thích và có thể chỉnh 10 loại tin theo tài khoản. Tắt đẩy vẫn giữ hộp tin /notifications trong 720 giờ.

1. Nâng cấp đến V23, kiểm tra quyền và hộp tin với PUSH_ENABLED=false. Chưa chạy tiến trình đồng bộ Real. Kiểm tra ưu tiên sau khi lọc và tính riêng tư khi đổi phiên.
2. Trên bản thử Real có nguồn hợp lệ, bật REAL_SYNC_ENABLED=true để chạy nhập và nhắc trước 15 phút. Kiểm tra lịch bị đổi hoặc hủy trước khi mở đẩy. Demo và kho Free không thay cho luồng trực tiếp.
3. Trên Demo dùng khóa VAPID thử riêng, cấu hình PUBLIC_ORIGIN, VAPID_PUBLIC_KEY, VAPID_PRIVATE_KEY, VAPID_SUBJECT và PUSH_ENABLED=true theo [quickstart](specs/003-add-notification-settings/quickstart.md). Chạy `docker compose --profile push up -d --build --wait`. Chỉ sender nhận khóa riêng. Không dùng sender Demo cho schema khác.

Khi có lỗi, dừng sender và làm theo [quy trình phục hồi](specs/003-add-notification-settings/quickstart.md#dừng-và-khôi-phục). Trong thử nghiệm với bộ nhận giả, 2.000 lượt quá hạn không được gửi lại, 1.000 lượt mới được nhận. Phép thử không đo tốc độ nhà cung cấp. [Độ phủ](specs/003-add-notification-settings/coverage.md) còn thiếu quyết định phạt đền độc lập của Highlightly. [Báo cáo nghiệm thu](specs/003-add-notification-settings/validation.md) tách kết quả dữ liệu thử và nguồn thực.
