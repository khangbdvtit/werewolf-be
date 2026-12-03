# Kiến trúc hệ thống

## 1. Bức tranh tổng thể

```
                 ┌──────────────────────────────┐
                 │  Trình duyệt (werewolf-fe)   │
                 │  React + TS + Vite           │
                 └──┬─────────┬──────────┬──────┘
         HTTPS REST │   WSS   │ STOMP    │ WebRTC (media)
                    ▼         ▼          ▼
        ┌─────────────────────────┐   ┌──────────────┐   ┌──────────┐
        │ werewolf-be (Spring Boot)│──▶│ LiveKit SFU  │◀─▶│ TURN     │
        │  REST /api/v1            │   │ (self-host)  │   │ (coturn) │
        │  STOMP /ws               │   └──────────────┘   └──────────┘
        │  Game engine + timers    │   server API: cấp token, đổi quyền mic
        └───┬──────────────┬───────┘
            │              │
            ▼              ▼
     ┌────────────┐  ┌───────────┐
     │ PostgreSQL │  │  Redis    │
     │ (bền vững) │  │ (live)    │
     └────────────┘  └───────────┘
```

- **werewolf-be** là một modular monolith (ADR-0001). Server là nguồn sự thật duy nhất của trạng thái game (ADR-0008): client chỉ gửi *ý định* (vote, chọn mục tiêu), server kiểm tra và phát sự kiện.
- **PostgreSQL**: user, refresh token, lịch sử ván đã kết thúc.
- **Redis**: phòng đang mở (metadata, mã phòng, thành viên) và trạng thái sống của ván (người trong phòng, pha hiện tại, vai trò, phiếu bầu, deadline). Mất Redis = mất ván đang chơi, chấp nhận ở MVP.
- **LiveKit**: media voice (MVP chỉ audio + ảnh đại diện, không video). BE cấp access token và đổi quyền publish/subscribe của từng người khi đổi pha (ADR-0006).

## 2. Cấu trúc package BE (package by feature)

```
com.werewolf
├── auth      # Google ID-token, guest, JWT, refresh token, SecurityConfig
├── user      # User entity, /me
├── room      # Tạo/tham gia/rời phòng, mã phòng, lookup, mời qua email
├── game      # Engine: state machine, vai trò, phân vai, xử lý đêm/ngày, timer
├── rtc       # Cấp LiveKit token, đồng bộ quyền mic theo pha
└── common    # Lỗi (ProblemDetail), cấu hình WebSocket, tiện ích chung
```

Quy tắc phụ thuộc: `game` → `room` → `user`; `rtc` lắng nghe sự kiện của `game` (Spring `ApplicationEvent`), không gọi ngược. `common` không phụ thuộc feature nào. Mỗi feature có `web` (controller), `service`, `repository`/`store` riêng; không truy cập repository của feature khác trực tiếp, đi qua service.

## 3. Luồng chính

### 3.1 Đăng nhập
0. Trong lúc chưa có Google Client ID, BE chạy chế độ mock (`APP_AUTH_GOOGLE_MOCK=true`, xem REST.md).
1. FE dùng Google Identity Services lấy **ID token** → `POST /api/v1/auth/google`.
2. BE verify chữ ký + `aud` = client ID của mình → upsert user → trả `accessToken` (JWT, 15 phút) + `refreshToken` (opaque, 30 ngày, lưu hash trong DB, xoay vòng mỗi lần dùng).
3. Khách: `POST /api/v1/auth/guest { displayName }` → tạo user `GUEST`, cùng dạng token. Guest có thể nâng cấp lên Google sau (ngoài MVP).

### 3.2 Tạo phòng và mời
1. `POST /api/v1/rooms` → phòng có `code` 6 ký tự (ADR-0009), link mời `https://<fe-host>/r/<code>`.
2. Mời: người dùng copy link hoặc mã và tự gửi qua mạng xã hội (mời qua email: sau MVP).
3. Ô tìm kiếm: FE gửi nguyên chuỗi người dùng nhập tới `GET /rooms/lookup?q=...`; BE tách mã từ link hoặc chuẩn hoá mã, trả phòng hoặc 404.

### 3.3 Trong phòng và trong ván
1. `POST /rooms/{code}/join` (REST, idempotent) → được vào danh sách người chơi.
2. Mở WebSocket `/ws`, STOMP `CONNECT` với `Authorization: Bearer <jwt>`, subscribe `/topic/rooms/{code}` và `/user/queue/events`.
3. Lấy token LiveKit: `POST /rooms/{code}/rtc-token`, kết nối LiveKit.
4. Chủ phòng gửi `START`. Engine phân vai, chạy state machine (xem GAME_RULES.md), mỗi lần đổi pha:
   - ghi Redis (có `version`),
   - phát sự kiện STOMP,
   - phát `PhaseChangedEvent` nội bộ → `rtc` đổi quyền mic trên LiveKit.
5. Kết thúc ván: ghi kết quả vào Postgres, phòng quay về `LOBBY`.

### 3.4 Mất kết nối
Client nối lại → gửi `/app/rooms/{code}/sync` → nhận `ROOM_SNAPSHOT` đầy đủ (chỉ chứa thông tin người đó được phép biết). Mọi sự kiện có `seq` tăng dần; client thấy hổng `seq` thì tự `sync`.

## 4. Timer và tính đồng thời
- MVP chạy **một instance BE**. Timer pha dùng `ScheduledExecutorService`; deadline lưu trong Redis nên khi restart có thể khôi phục (đọc deadline, lên lịch lại).
- Mọi thay đổi trạng thái của một phòng đi qua một lock theo phòng (single-threaded per room) để tránh race giữa action người chơi và timer.
- Mở rộng nhiều instance (sau MVP): STOMP broker relay (RabbitMQ) hoặc Redis pub/sub + phân phòng theo instance. Không thiết kế trước.

## 5. Bảo mật
- Mọi REST trừ `/auth/**`, `/actuator/health` và `GET /rooms/lookup`, `GET /rooms/{code}` (xem trước phòng) đều cần JWT.
- WebSocket xác thực ở frame `CONNECT`; server kiểm tra quyền khi `SUBSCRIBE` vào `/topic/rooms/{code}` (phải là thành viên phòng).
- **Không bao giờ** gửi vai trò của người khác qua topic chung. Thông tin riêng (vai của mình, kết quả soi, đồng bọn sói) chỉ qua `/user/queue/events`.
- CORS chỉ cho origin FE cấu hình qua env.
- Rate limit `auth/guest` (sau sprint 1).

## 6. Cấu hình (env)
BE đọc cấu hình từ `application.yml` + biến môi trường. Các khoá chính: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`, `JWT_SECRET`, `GOOGLE_CLIENT_ID`, `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`, `APP_FE_BASE_URL`, `APP_CORS_ORIGINS`, `APP_AUTH_GOOGLE_MOCK`. Danh sách chuẩn nằm ở `.env.example` (Backend sở hữu).

## 7. Quan sát
Actuator `health`, `info`, `metrics`. Log JSON có `roomCode`, `userId`, `gameId` trong MDC. Đủ cho MVP.
