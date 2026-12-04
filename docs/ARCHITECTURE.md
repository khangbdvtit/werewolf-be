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
- **PostgreSQL**: user, refresh token (lịch sử ván: sau MVP).
- **Redis**: phòng đang mở và trạng thái ván đang chơi (ADR-0003). Mất Redis = mất ván đang chơi, chấp nhận ở MVP.
- **LiveKit**: chỉ audio. BE cấp token và đổi quyền nói/nghe theo pha (ADR-0006, ⏳ chưa làm).

## 2. Cấu trúc package BE (package by feature)

```
com.werewolf
├── auth      # Google ID-token, guest, JWT, refresh token, SecurityConfig
├── user      # User entity, /me
├── room      # Phòng, mã phòng, lookup, join/leave, cài đặt, chat lobby, RoomLocks, GameHooks
├── game      # GameEngine thuần + GameService (lock, Redis, timer, STOMP)
├── rtc       # ⏳ Cấp LiveKit token, đồng bộ quyền mic theo pha
└── common    # Lỗi (ProblemDetail), cấu hình WebSocket, tiện ích chung
```

Quy tắc phụ thuộc: `game` → `room` → `user`. `room` gọi sang game chỉ qua interface `GameHooks` (game hiện thực); cả hai dùng chung `RoomLocks` (một lock mỗi phòng). `rtc` sẽ lắng nghe sự kiện của `game`, không gọi ngược. `common` không phụ thuộc feature nào. Mỗi feature có `web` (controller), `service`, `repository`/`store` riêng; không truy cập repository của feature khác trực tiếp, đi qua service.

## 3. Luồng chính

Chi tiết endpoint và sự kiện ở `docs/api/`; ở đây chỉ là thứ tự.

1. **Đăng nhập**: FE lấy Google ID token (hoặc mock khi dev) → `POST /auth/google`, hoặc `POST /auth/guest` → access JWT 15 phút + refresh token xoay vòng (ADR-0005).
2. **Phòng**: `POST /rooms` → mã 6 ký tự (ADR-0009), link `https://<fe>/r/<code>`; người khác dán mã hoặc link vào `GET /rooms/lookup?q=` rồi `POST /rooms/{code}/join`.
3. **Realtime**: STOMP `CONNECT` với Bearer JWT → subscribe `/topic/rooms/{code}` và `/user/queue/events`.
4. **Ván**: host `POST /rooms/{code}/start` → engine chạy state machine (GAME_RULES §3). Mỗi lần đổi pha: ghi Redis (có `version`) → phát STOMP → hẹn giờ pha mới. Hết ván → phòng về LOBBY.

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
- Sai mật khẩu phòng 5 lần → khoá 30s. Rate limit `auth/guest`: chưa làm.

## 6. Cấu hình và quan sát
Biến môi trường: `.env.example` (mặc định trong `application.yml` khớp docker-compose). Actuator: `health`, `info`, `metrics`.
