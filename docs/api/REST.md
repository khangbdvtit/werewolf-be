# REST API contract — v1

Base URL: `/api/v1`. JSON, UTF-8, `camelCase`. Thời gian là ISO-8601 UTC (`2026-12-03T03:00:00Z`).
Xác thực: header `Authorization: Bearer <accessToken>` (trừ các endpoint ghi chú **public**).

Mọi thay đổi hợp đồng: sửa file này trước, Tech Lead duyệt, rồi BE + FE cùng làm (xem TEAM.md).

## Lỗi

Theo RFC 9457 (`application/problem+json`, Spring `ProblemDetail`), luôn có `code` ổn định để FE map thông báo:

```json
{
  "type": "about:blank",
  "title": "Room is full",
  "status": 409,
  "detail": "Room K7Q2MX already has 20 players",
  "code": "ROOM_FULL",
  "instance": "/api/v1/rooms/K7Q2MX/join"
}
```

| code | status | Khi nào |
|---|---|---|
| `VALIDATION_FAILED` | 400 | Body sai; kèm `errors: [{field, message}]` |
| `UNAUTHENTICATED` | 401 | Thiếu/sai/hết hạn access token |
| `INVALID_GOOGLE_TOKEN` | 401 | ID token Google không hợp lệ |
| `INVALID_REFRESH_TOKEN` | 401 | Refresh token sai/đã dùng/hết hạn |
| `FORBIDDEN` | 403 | Không có quyền (vd. không phải chủ phòng) |
| `ROOM_NOT_FOUND` | 404 | Mã/link không khớp phòng nào |
| `ROOM_FULL` | 409 | Đã đủ `maxPlayers` |
| `GAME_IN_PROGRESS` | 409 | Phòng đang chơi, không vào/đổi cài đặt được |
| `NOT_ENOUGH_PLAYERS` | 409 | Bắt đầu khi < 8 người |
| `RATE_LIMITED` | 429 | Quá nhiều request |

## Kiểu dữ liệu dùng chung

```ts
type User = {
  id: string;            // UUID
  displayName: string;   // 2–24 ký tự
  avatarUrl: string | null;
  kind: "GOOGLE" | "GUEST";
};

type AuthResponse = {
  accessToken: string;   // JWT, 15 phút
  refreshToken: string;  // opaque, 30 ngày, xoay vòng
  expiresIn: number;     // giây
  user: User;
};

type RoomSummary = {
  code: string;          // 6 ký tự, vd "K7Q2MX" (ADR-0009)
  name: string;
  hostId: string;
  status: "LOBBY" | "IN_GAME";
  playerCount: number;
  maxPlayers: number;    // 8–20
  inviteUrl: string;     // https://<fe>/r/K7Q2MX
};

type RoomDetail = RoomSummary & {
  players: { id: string; displayName: string; avatarUrl: string | null; isHost: boolean; connected: boolean }[];
  settings: RoomSettings;
};

type RoomSettings = {
  maxPlayers: number;            // 8–20
  nightSeconds: number;          // mặc định 60, 30–180
  discussionSeconds: number;     // mặc định 120, 30–600
  voteSeconds: number;           // mặc định 45, 15–120
  revealRoleOnDeath: boolean;    // mặc định true
};
```

## Auth

### `POST /auth/google` — public
Body `{ "idToken": "<Google ID token>" }` → `200 AuthResponse`. Tạo user nếu chưa có (khoá theo Google `sub`).

### `POST /auth/guest` — public
Body `{ "displayName": "Mèo Đen" }` → `200 AuthResponse`. Rate limit theo IP.

### `POST /auth/refresh` — public
Body `{ "refreshToken": "..." }` → `200 AuthResponse` (refresh token mới; token cũ vô hiệu). Dùng lại token cũ → `401 INVALID_REFRESH_TOKEN` và thu hồi cả chuỗi.

### `POST /auth/logout`
Body `{ "refreshToken": "..." }` → `204`.

## User

### `GET /me` → `200 User`
### `PATCH /me`
Body `{ "displayName"?: string }` → `200 User`. Không đổi được khi đang trong ván.

## Room

### `POST /rooms`
Body `{ "name"?: string, "settings"?: Partial<RoomSettings> }` → `201 RoomDetail`. Người tạo là host và tự động là người chơi. Một user chỉ ở một phòng tại một thời điểm: tạo phòng mới sẽ tự rời phòng cũ đang `LOBBY` (đang `IN_GAME` → `409 GAME_IN_PROGRESS`).

### `GET /rooms/lookup?q=<chuỗi người dùng nhập>` — public
Một endpoint cho ô tìm kiếm. BE chấp nhận:
- mã: `K7Q2MX`, `k7q2mx`, ` K7Q-2MX ` (bỏ khoảng trắng/gạch, upper-case);
- link: bất kỳ URL nào có path `/r/<code>` hoặc query `?room=<code>`.

→ `200 RoomSummary` hoặc `404 ROOM_NOT_FOUND`.

### `GET /rooms/{code}` — public
→ `200 RoomSummary` (xem trước khi vào). Thành viên phòng gọi kèm token → `200 RoomDetail`.

### `POST /rooms/{code}/join`
→ `200 RoomDetail`. Idempotent (đã ở trong phòng thì trả về như cũ). Lỗi: `ROOM_FULL`, `GAME_IN_PROGRESS`, `ROOM_NOT_FOUND`.

### `POST /rooms/{code}/leave` → `204`
Host rời thì chuyển host cho người vào sớm nhất còn lại; phòng trống bị đóng. Rời giữa ván = bị coi là chết (`LEFT`).

### `PATCH /rooms/{code}/settings` (host, chỉ khi `LOBBY`)
Body `Partial<RoomSettings>` → `200 RoomDetail`.

### `POST /rooms/{code}/kick` (host, chỉ khi `LOBBY`)
Body `{ "userId": "..." }` → `204`.

### `POST /rooms/{code}/invites`
Body `{ "emails": ["a@x.com"] }` (tối đa 10/lần, 30/giờ/user) → `202 { "sent": 1 }`. Email chứa `inviteUrl`. Không cần người nhận có tài khoản.

### `POST /rooms/{code}/start` (host)
→ `202`. Kết quả đến qua WebSocket (`GAME_STARTED`). Lỗi: `NOT_ENOUGH_PLAYERS`, `GAME_IN_PROGRESS`.
> Bắt đầu ván qua REST để có mã lỗi đồng bộ; mọi hành động *trong* ván đi qua STOMP.

## RTC

### `POST /rooms/{code}/rtc-token` (thành viên phòng)
```json
{
  "url": "wss://livekit.example.com",
  "identity": "<userId>",
  "room":     { "roomName": "room-K7Q2MX",        "token": "<LiveKit JWT>" },
  "wolfRoom": { "roomName": "room-K7Q2MX-wolves", "token": "<LiveKit JWT>" }
}
```
`wolfRoom` chỉ có khi người gọi là Sói còn sống trong ván đang chạy (ngược lại `null`). FE gọi lại endpoint này sau `GAME_STARTED`. Token hạn 6 giờ. Quyền publish/subscribe *không* cố định trong token mà được BE cập nhật qua LiveKit server API mỗi khi đổi pha (xem `infra/README.md` §2).

## Lịch sử (sau MVP, để dành chỗ)
`GET /me/games` — danh sách ván đã chơi.

## Hệ thống
`GET /actuator/health` — public.
