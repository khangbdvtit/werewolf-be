# REST API contract — v1

Base URL: `/api/v1`. JSON, UTF-8, `camelCase`. Thời gian là ISO-8601 UTC (`2026-12-03T03:00:00Z`).
Xác thực: header `Authorization: Bearer <accessToken>` (trừ các endpoint ghi chú **public**).

Mọi thay đổi hợp đồng: sửa file này trước, Tech Lead duyệt, rồi BE + FE cùng làm (xem TEAM.md).

Cột **Có** trong mục lục: ✅ đã hiện thực ở BE, ⏳ chưa.

| Endpoint | Có |
|---|---|
| `POST /auth/google`, `POST /auth/guest`, `POST /auth/refresh`, `POST /auth/logout` | ✅ |
| `GET /me`, `GET /me/room` | ✅ |
| `PATCH /me` | ⏳ |
| `POST /rooms`, `GET /rooms/lookup`, `GET /rooms/{code}`, `POST /rooms/{code}/join`, `POST /rooms/{code}/leave`, `PATCH /rooms/{code}/settings` | ✅ |
| `POST /rooms/{code}/kick`, `POST /rooms/{code}/start`, `POST /rooms/{code}/rtc-token` | ⏳ |

## Lỗi

Theo RFC 9457 (`application/problem+json`, Spring `ProblemDetail`), luôn có `code` ổn định để FE map thông báo:

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "Room K7Q2MX is full",
  "code": "ROOM_FULL",
  "instance": "/api/v1/rooms/K7Q2MX/join"
}
```

| code | status | Khi nào |
|---|---|---|
| `VALIDATION_FAILED` | 400 | Body/tham số sai; kèm `errors: [{field, message}]` |
| `UNAUTHENTICATED` | 401 | Thiếu/sai/hết hạn access token |
| `INVALID_GOOGLE_TOKEN` | 401 | ID token Google không hợp lệ |
| `INVALID_REFRESH_TOKEN` | 401 | Refresh token sai/đã dùng/hết hạn |
| `FORBIDDEN` | 403 | Không có quyền (vd. không phải host, không phải thành viên) |
| `ROOM_NOT_FOUND` | 404 | Mã/link không khớp phòng nào đang mở |
| `ROOM_FULL` | 409 | Đã đủ `maxPlayers` thành viên |
| `GAME_IN_PROGRESS` | 409 | Phòng đang chơi, không vào/đổi cài đặt được |
| `NOT_ENOUGH_PLAYERS` | 409 | Bắt đầu khi < 8 người chơi |
| `RATE_LIMITED` | 429 | Quá nhiều request (chưa bật) |

## Kiểu dữ liệu dùng chung

```ts
type User = {
  id: string;            // UUID
  displayName: string;   // 2–24 ký tự (đã trim)
  avatarUrl: string | null;  // Google: ảnh Google; guest: null → FE tự vẽ avatar từ id/tên
  kind: "GOOGLE" | "GUEST";
};

type AuthResponse = {
  accessToken: string;   // JWT HS256, 15 phút; claim: sub=userId, name, kind
  refreshToken: string;  // opaque, 30 ngày, xoay vòng
  expiresIn: number;     // giây, của accessToken
  user: User;
};

type RoomSummary = {
  code: string;          // 6 ký tự, vd "K7Q2MX" (ADR-0009)
  name: string;
  hostId: string;
  status: "LOBBY" | "IN_GAME";
  playerCount: number;   // số thành viên hiện tại
  maxPlayers: number;
  inviteUrl: string;     // https://<fe>/r/K7Q2MX — FE hiển thị nút copy link + copy mã
};

type Member = {
  id: string;
  displayName: string;
  avatarUrl: string | null;
  isHost: boolean;
  connected: boolean;    // đang có kết nối WebSocket
};

type RoomDetail = RoomSummary & {
  players: Member[];     // theo thứ tự vào phòng (cả quản trò nếu là người)
  settings: RoomSettings;
};

type RoomSettings = {
  maxPlayers: number;            // số thành viên tối đa, 8–20, mặc định 12 (tính cả quản trò là người)
  nightSeconds: number;          // mặc định 60, 30–180
  discussionSeconds: number;     // mặc định 120, 30–600
  voteSeconds: number;           // mặc định 45, 15–120
  revealRoleOnDeath: boolean;    // mặc định true
  roleDealing: "AUTO" | "PICK";         // mặc định AUTO: hệ thống chia; PICK: người chơi tự lật thẻ (GAME_RULES §2.1)
  narrator: {
    mode: "AUTO" | "RANDOM" | "PLAYER";   // mặc định AUTO (hệ thống)
    playerId: string | null;             // bắt buộc khi mode = PLAYER, phải là thành viên
  };
};
```

## Auth

### `POST /auth/google` — public
Body `{ "idToken": "<Google ID token>" }` → `200 AuthResponse`. Tạo user nếu chưa có (khoá theo Google `sub`).

**Chế độ mock** (`APP_AUTH_GOOGLE_MOCK=true`, mặc định ở dev cho tới khi có Client ID thật): `idToken` có dạng
`mock:<sub>:<displayName>[:<email>]`, ví dụ `mock:alice:Alice`. Cùng `<sub>` → cùng user. Sai dạng → `401 INVALID_GOOGLE_TOKEN`. Ở production cờ này phải tắt; khi tắt, BE verify ID token thật bằng JWKS của Google (`iss`, `aud` = `GOOGLE_CLIENT_ID`, `exp`).

### `POST /auth/guest` — public
Body `{ "displayName": "Mèo Đen" }` → `200 AuthResponse`.

### `POST /auth/refresh` — public
Body `{ "refreshToken": "..." }` → `200 AuthResponse` (refresh token mới; token cũ vô hiệu). Dùng lại token đã xoay → `401 INVALID_REFRESH_TOKEN` và thu hồi mọi refresh token của user đó.

### `POST /auth/logout` — public
Body `{ "refreshToken": "..." }` → `204` (kể cả token không tồn tại).

## User

### `GET /me` → `200 User`
### `GET /me/room` → `200 RoomDetail` hoặc `204` nếu không ở phòng nào
Dùng khi FE tải lại trang để đưa người dùng về phòng đang ở.
### `PATCH /me` ⏳
Body `{ "displayName"?: string }` → `200 User`.

## Room

Mỗi user ở **tối đa một phòng**. Vào/tạo phòng mới khi đang ở phòng `LOBBY` khác → tự rời phòng cũ. Đang ở phòng `IN_GAME` → `409 GAME_IN_PROGRESS`.
Phòng không có thành viên bị đóng ngay; phòng `LOBBY` không hoạt động 2 giờ tự hết hạn.

### `POST /rooms`
Body `{ "name"?: string (≤ 40, mặc định "Phòng của <tên>"), "settings"?: Partial<RoomSettings> }` → `201 RoomDetail`. Người tạo là host và là thành viên đầu tiên.

### `GET /rooms/lookup?q=<chuỗi người dùng nhập>` — public
Một endpoint cho ô tìm kiếm. BE chấp nhận:
- mã: `K7Q2MX`, `k7q2mx`, ` K7Q-2MX ` (bỏ khoảng trắng/gạch, upper-case, `O→0`, `I/L→1`);
- link: URL có path `/r/<code>` hoặc query `?room=<code>`.

→ `200 RoomSummary`, `400 VALIDATION_FAILED` (chuỗi không ra được mã hợp lệ) hoặc `404 ROOM_NOT_FOUND`.

### `GET /rooms/{code}` — public
→ `200 RoomSummary` (xem trước khi vào). Thành viên gọi kèm token → `200 RoomDetail`. `{code}` được chuẩn hoá như trên.

### `POST /rooms/{code}/join`
→ `200 RoomDetail`. Idempotent. Phát `PLAYER_JOINED`. Lỗi: `ROOM_FULL`, `GAME_IN_PROGRESS`, `ROOM_NOT_FOUND`.
Trong ván: người đã rời ván được vào lại làm khán giả đã chết; người khác → `409 GAME_IN_PROGRESS`.

### `POST /rooms/{code}/leave` → `204`
Phát `PLAYER_LEFT`. Host rời → host chuyển cho người vào sớm nhất còn lại. Người đang được chọn làm quản trò rời → quản trò về `AUTO` (phát `SETTINGS_UPDATED`). Phòng trống bị đóng.

### `PATCH /rooms/{code}/settings` (host, chỉ khi `LOBBY`)
Body `Partial<RoomSettings>` (với `narrator` phải gửi cả object) → `200 RoomDetail`. Phát `SETTINGS_UPDATED`. `maxPlayers` không được nhỏ hơn số thành viên hiện tại.

### `POST /rooms/{code}/kick` ⏳ (host, chỉ khi `LOBBY`)
Body `{ "userId": "..." }` → `204`.

### `POST /rooms/{code}/start` ⏳ (host)
→ `202`. Kết quả đến qua WebSocket (`GAME_STARTED`). Lỗi: `NOT_ENOUGH_PLAYERS` (< 8 người chơi, không tính quản trò là người), `GAME_IN_PROGRESS`.
> Bắt đầu ván qua REST để có mã lỗi đồng bộ; mọi hành động *trong* ván đi qua STOMP.

## RTC ⏳

### `POST /rooms/{code}/rtc-token` (thành viên phòng)
```json
{
  "url": "wss://livekit.example.com",
  "identity": "<userId>",
  "room":     { "roomName": "room-K7Q2MX",        "token": "<LiveKit JWT>" },
  "wolfRoom": { "roomName": "room-K7Q2MX-wolves", "token": "<LiveKit JWT>" }
}
```
Chỉ audio (không video). `wolfRoom` chỉ có khi người gọi là Sói còn sống hoặc là quản trò (người) trong ván đang chạy, ngược lại `null`. FE gọi lại endpoint này sau `GAME_STARTED`. Token hạn 6 giờ. Quyền publish/subscribe do BE cập nhật qua LiveKit server API mỗi khi đổi pha (xem `infra/README.md` §2).

## Ngoài MVP
- `POST /rooms/{code}/invites` — mời qua email (MVP chỉ copy link/mã).
- `GET /me/games` — lịch sử ván.

## Hệ thống
`GET /actuator/health` — public.
