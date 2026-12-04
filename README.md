# werewolf-be

Backend cho game Ma Sói online (8–20 người, voice/video). Java 21, Spring Boot 4, PostgreSQL, Redis, STOMP WebSocket, LiveKit.

Tài liệu kiến trúc, hợp đồng API, luật chơi: [docs/](docs/README.md).

## Yêu cầu
- JDK 21
- Docker (cho Postgres/Redis/LiveKit local và test tích hợp)
- Không cần cài Maven: dùng `./mvnw` (Windows: `mvnw.cmd`)

## Chạy local

```bash
cp .env.example .env          # chỉnh nếu cần
docker compose up -d          # postgres, redis, livekit (xem infra/README.md)
./mvnw spring-boot:run
```

Kiểm tra: `curl http://localhost:8080/actuator/health` → `{"status":"UP"}`.

### Windows (PowerShell)

```powershell
cd werewolf-be
docker compose up -d postgres redis      # Docker Desktop phải đang chạy
.\mvnw.cmd spring-boot:run              # mở http://127.0.0.1:8080
```

Không bắt buộc có file `.env`: giá trị mặc định trong `application.yml` đã khớp docker-compose (DB `werewolf`/`werewolf`, Redis 6379, mock Google bật).
Lỗi `Unable to establish loopback connection`: chạy `$env:JAVA_TOOL_OPTIONS="-Djdk.net.unixdomain.tmpdir=C:/khong-ton-tai"` rồi chạy lại.
Lỗi `Port 8080 was already in use`: một bản BE khác đang chạy, tắt nó (`Get-NetTCPConnection -LocalPort 8080` để xem PID).
Cổng 5432 đã bị Postgres cài sẵn trên máy chiếm: tắt service đó hoặc đổi cổng trong docker-compose và `DB_URL`.

Không muốn dùng docker compose: `./mvnw spring-boot:test-run` dựng Postgres + Redis bằng Testcontainers (cần Docker đang chạy).

Biến môi trường: xem [.env.example](.env.example). App tự đọc file `.env` ở thư mục chạy (`spring.config.import`); biến môi trường thật vẫn được ưu tiên hơn. Test tích hợp luôn ép Google mock dù `.env` bật Google thật.

## Test

```bash
./mvnw verify
```

- Test đơn vị/slice chạy không cần Docker.
- Test tích hợp (`*IntegrationTest`) dùng Testcontainers, tự bỏ qua nếu máy không có Docker; CI luôn chạy.
- Lỗi `Unable to establish loopback connection` trên Windows (JDK không tạo được Unix socket trong thư mục TEMP): chạy với
  `JAVA_TOOL_OPTIONS=-Djdk.net.unixdomain.tmpdir=C:/khong-ton-tai` để JDK dùng TCP loopback thay thế.

## Đăng nhập khi dev

Google đang ở chế độ mock (`APP_AUTH_GOOGLE_MOCK=true`): gửi `idToken` dạng `mock:<sub>:<tên>`, ví dụ
`mock:alice:Alice`. Khi có Google Client ID thật: đặt `APP_AUTH_GOOGLE_MOCK=false` và `GOOGLE_CLIENT_ID`.

## Cấu trúc

```
src/main/java/com/werewolf
├── auth   user   room   game   rtc     # package theo feature (docs/ARCHITECTURE.md §2)
└── common/config                          # Security, WebSocket, AppProperties
src/main/resources
├── application.yml
└── db/migration                           # Flyway V{n}__mo_ta.sql
```

## Quy ước
Conventional Commits, branch `feat/...`, hợp đồng API sửa ở `docs/api` trước khi code. Chi tiết: [docs/TEAM.md](docs/TEAM.md).
