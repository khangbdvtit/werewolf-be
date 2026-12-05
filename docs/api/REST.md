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
| (sprint 2) tên phòng bắt buộc, mật khẩu, `roleCounts`, khán giả, ảnh mặc định, chat LOBBY | ✅ |
| `POST /rooms`, `GET /rooms/lookup`, `GET /rooms/{code}`, `POST /rooms/{code}/join`, `POST /rooms/{code}/leave`, `PATCH /rooms/{code}/settings` | ✅ |
| `POST /rooms/{code}/start` | ✅ |
| `POST /rooms/{code}/kick`, `POST /rooms/{code}/lock`, `POST /rooms/{code}/narrator` | ✅ |
| `POST /rooms/{code}/bots` | ✅ |
| `POST /rooms/{code}/rtc-token` | ✅ |
| `POST /rooms/{code}/mute` | ✅ |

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
| `WRONG_PASSWORD` | 403 | Phòng có mật khẩu mà thiếu hoặc sai |
| `ROOM_LOCKED` | 403 | Chủ phòng đã khoá phòng, người ngoài không vào được |
| `KICKED` | 403 | Người này đã bị chủ phòng mời ra, không vào lại phòng này được |
| `ROOM_FULL` | 409 | Đã đủ `maxPlayers` thành viên (hoặc đủ 20 khán giả khi đang chơi) |
| `GAME_IN_PROGRESS` | 409 | Phòng đang chơi, không vào/đổi cài đặt được |
| `NOT_ENOUGH_PLAYERS` | 409 | Bắt đầu khi < 8 người chơi |
| `ROLE_COUNT_MISMATCH` | 409 | Bắt đầu khi tổng số thẻ vai ≠ số người chơi |
| `RATE_LIMITED` | 429 | Quá nhiều request (hiện dùng cho: sai mật khẩu phòng 5 lần) |
| `PLAYER_NOT_IN_ROOM` | 409 | Người được nhắc tới không ở trong phòng |
| `RTC_UNAVAILABLE` | 503 | Chưa cấu hình LiveKit (thiếu `LIVEKIT_*`), không cấp được token voice |

## Kiểu dữ liệu dùng chung

```ts
type User = {
  id: string;            // UUID
  displayName: string;   // 2–24 ký tự (đã trim)
  avatarUrl: string;     // Google: ảnh Google; khách (hoặc Google không có ảnh): ảnh mặc định APP_DEFAULT_AVATAR_URL (mặc định "/avatars/default.png", file do FE phục vụ)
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
  hasPassword: boolean;  // FE hỏi mật khẩu trước khi gọi join
  locked: boolean;       // chủ phòng đã khoá: người ngoài không vào được
  inviteUrl: string;     // https://<fe>/r/K7Q2MX — FE hiển thị nút copy link + copy mã
};

type Member = {
  id: string;
  displayName: string;
  avatarUrl: string;
  isHost: boolean;
  isSpectator: boolean;  // vào khi ván đang chạy (GAME_RULES §4.2)
  connected: boolean;    // đang có kết nối WebSocket (bot luôn true)
  isBot: boolean;        // người chơi giả do server điều khiển (GAME_RULES §4.3)
};

type RoomDetail = RoomSummary & {
  players: Member[];     // theo thứ tự vào phòng (cả quản trò nếu là người và khán giả)
  settings: RoomSettings;
};

type RoomSettings = {
  maxPlayers: number;            // số thành viên tối đa, 8–20, mặc định 12 (tính cả quản trò là người)
  nightSeconds: number;          // mặc định 45, 30–180
  discussionSeconds: number;     // mặc định 180, 30–600
  voteSeconds: number;           // mặc định 60, 15–120
  roleCounts: Partial<Record<Role, number>>;  // số thẻ từng vai (GAME_RULES §2). Gửi cả object khi sửa; vai không có = 0.
                                 // mặc định { WEREWOLF: 2, SEER: 1, BODYGUARD: 1, WITCH: 1, VILLAGER: 3 }
  roleDealing: "AUTO" | "PICK";         // mặc định PICK: người chơi tự lật thẻ trên lưới; AUTO: hệ thống chia (GAME_RULES §2.1)
  narrator: {
    mode: "AUTO" | "RANDOM" | "PLAYER";   // mặc định AUTO (hệ thống)
    playerId: string | null;             // bắt buộc khi mode = PLAYER, phải là thành viên
  };
};

type Role = "WEREWOLF" | "CURSED_WOLF" | "SEER" | "BODYGUARD" | "WITCH" | "HUNTER" | "SILENCER" | "MINION" | "VILLAGER";
```

## Auth

### `POST /auth/google` — public
Body `{ "idToken": "<Google ID token>" }` → `200 AuthResponse` (cùng kiểu với khách: access + refresh token của app, ký bằng `JWT_SECRET`).

**Chế độ thật** (`APP_AUTH_GOOGLE_MOCK=false` + `GOOGLE_CLIENT_ID`): FE lấy ID token bằng Google Identity Services ("Sign in with Google", trường `credential` trong callback, cùng Client ID với `VITE_GOOGLE_CLIENT_ID`) và gửi nguyên chuỗi lên đây. BE kiểm chữ ký theo JWKS của Google, `iss` ∈ {`accounts.google.com`, `https://accounts.google.com`}, `aud` = `GOOGLE_CLIENT_ID`, `exp` chưa qua. Sai bất kỳ điều nào → `401 INVALID_GOOGLE_TOKEN`. FE không cần Client Secret.

User: khoá theo Google `sub`; lần đầu tạo user `kind: "GOOGLE"` với tên Google. Mỗi lần đăng nhập cập nhật email và ảnh (`picture`) từ Google; **tên không bị ghi đè** (người dùng có thể đã đổi tên trong app). Đăng nhập khách (`/auth/guest`) vẫn giữ nguyên.

**Chế độ mock** (`APP_AUTH_GOOGLE_MOCK=true`, mặc định khi không cấu hình; test luôn dùng): `idToken` có dạng
`mock:<sub>:<displayName>[:<email>]`, ví dụ `mock:alice:Alice`. Cùng `<sub>` → cùng user. Sai dạng → `401 INVALID_GOOGLE_TOKEN`. Production phải tắt cờ này.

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
Body `{ "name": string (bắt buộc, 1–40 ký tự sau trim), "password"?: string (4–32 ký tự, không gửi = phòng mở), "settings"?: Partial<RoomSettings> }` → `201 RoomDetail`. Mật khẩu chỉ lưu dạng hash (BCrypt), không bao giờ trả về. Người tạo là host và là thành viên đầu tiên.

### `GET /rooms/lookup?q=<chuỗi người dùng nhập>` — public
Một endpoint cho ô tìm kiếm. BE chấp nhận:
- mã: `K7Q2MX`, `k7q2mx`, ` K7Q-2MX ` (bỏ khoảng trắng/gạch, upper-case, `O→0`, `I/L→1`);
- link: URL có path `/r/<code>` hoặc query `?room=<code>`.

→ `200 RoomSummary`, `400 VALIDATION_FAILED` (chuỗi không ra được mã hợp lệ) hoặc `404 ROOM_NOT_FOUND`.

### `GET /rooms/{code}` — public
→ `200 RoomSummary` (xem trước khi vào). Thành viên gọi kèm token → `200 RoomDetail`. `{code}` được chuẩn hoá như trên.

### `POST /rooms/{code}/join`
Body (tuỳ chọn) `{ "password"?: string }` → `200 RoomDetail`. Idempotent: đã là thành viên thì không cần mật khẩu (và vào lại được cả khi phòng đã khoá).
Người ngoài vào phòng đã khoá → `403 ROOM_LOCKED`; người đã bị mời ra → `403 KICKED`. Sai mật khẩu 5 lần trong 30 giây → `429 RATE_LIMITED` trong 30 giây (theo từng user + phòng). Link mời không bao giờ chứa mật khẩu. Phát `PLAYER_JOINED`. Lỗi: `WRONG_PASSWORD`, `ROOM_FULL`, `ROOM_NOT_FOUND`.
Phòng đang chơi: người vào thành khán giả (`isSpectator = true`, GAME_RULES §4.2).

### `POST /rooms/{code}/leave` → `204`
Phát `PLAYER_LEFT` (`kicked: false`). Host rời → host chuyển cho người kế tiếp trong danh sách (thứ tự vào phòng; host luôn đứng đầu nên đây là người vào sớm nhất còn lại). Đang chơi mà mất kết nối WS quá 60 giây cũng tính là rời (GAME_RULES §4). Người đang được chọn làm quản trò rời → quản trò về `AUTO` (phát `SETTINGS_UPDATED`). Phòng trống bị đóng.

### `PATCH /rooms/{code}/settings` (host, chỉ khi `LOBBY`)
Body `Partial<RoomSettings>` (với `narrator` phải gửi cả object) → `200 RoomDetail`. Phát `SETTINGS_UPDATED`. `maxPlayers` không được nhỏ hơn số thành viên hiện tại. `roleCounts` sai giới hạn (§2) → `400 VALIDATION_FAILED`.

### `POST /rooms/{code}/kick` (host, chỉ khi `LOBBY`)
Body `{ "userId": "..." }` → `204`. Người đó bị đưa ra khỏi phòng (phát `PLAYER_LEFT` với `kicked: true`) và không vào lại phòng này được (`403 KICKED`).
Lỗi: `403 FORBIDDEN` (không phải host), `409 GAME_IN_PROGRESS`, `409 PLAYER_NOT_IN_ROOM`, `400 VALIDATION_FAILED` (thiếu `userId` hoặc tự kick mình).

### `POST /rooms/{code}/bots` (host, chỉ khi `LOBBY`; không body)
→ `200 RoomDetail`. Thêm một bot chơi thử tên "Bot N" (ảnh mặc định), phát `PLAYER_JOINED` với `isBot: true`. Bot tính vào số người chơi và `maxPlayers`, không làm quản trò được (kể cả `RANDOM`). Bỏ bot bằng `POST /rooms/{code}/kick`. Phòng chỉ còn bot (người cuối rời) thì đóng.
Lỗi: `403 FORBIDDEN` (không phải host), `409 GAME_IN_PROGRESS`, `409 ROOM_FULL`.

### `POST /rooms/{code}/lock` (host, mọi lúc)
Body `{ "locked": boolean }` → `204`. Phát `ROOM_LOCKED { locked }` khi đổi. Phòng khoá: người ngoài không vào được (kể cả làm khán giả), thành viên hiện có vẫn ở lại và F5 vẫn vào lại được.

### `POST /rooms/{code}/narrator` (host, chỉ khi đang có ván)
Body `{ "playerId": string | null }` → `204`. Đổi quản trò giữa ván (GAME_RULES §1.1): `null` = hệ thống dẫn (`AUTO`), hoặc id của một **khán giả** (người không có vai). Quản trò cũ (nếu là người) thành khán giả. Phát `NARRATOR_CHANGED`.
Lỗi: `403 FORBIDDEN` (không phải host), `409 PHASE_MISMATCH` (không có ván), `400 VALIDATION_FAILED` (người được chọn không phải khán giả).

### `POST /rooms/{code}/start` (host)
→ `202`. Kết quả đến qua WebSocket (`GAME_STARTED`). Lỗi: `NOT_ENOUGH_PLAYERS` (< 8 người chơi, không tính quản trò là người), `ROLE_COUNT_MISMATCH`, `GAME_IN_PROGRESS`.
> Bắt đầu ván qua REST để có mã lỗi đồng bộ; mọi hành động *trong* ván đi qua STOMP.

## RTC

### `POST /rooms/{code}/rtc-token` (thành viên phòng hoặc khán giả; không body)
`200`:
```json
{
  "url": "wss://<project>.livekit.cloud",
  "identity": "<userId>",
  "canPublish": true,
  "room":     { "roomName": "room-K7Q2MX",        "token": "<LiveKit JWT>" },
  "wolfRoom": { "roomName": "room-K7Q2MX-wolves", "token": "<LiveKit JWT>" }
}
```
- Chỉ audio. Token hạn 6 giờ, `canPublishData=false`, `canPublishSources=[MICROPHONE]`. `canPublish` ở token = quyền tại thời điểm cấp: `false` với khán giả, người chết, người đang bị Pháp sư câm (và `false` ban đêm với người không phải Sói). Chỉ để FE hiển thị nút mic; **quyền thật do BE đặt trên LiveKit** mỗi khi đổi pha (client sửa gì cũng vô hiệu).
- `wolfRoom` chỉ có (khác `null`) khi người gọi là Sói còn sống hoặc quản trò là người, trong ván đang chạy; ngược lại `null`.
- Khi nào gọi: vào phòng, sau `GAME_STARTED`, và sau `ROLE_ASSIGNED` mới (vd. bị Sói nguyền). Không cần gọi lại mỗi pha: FE giữ kết nối, BE đổi quyền trên cùng participant; FE chỉ theo dõi sự kiện `ParticipantPermissionsChanged` của livekit-client để bật/tắt nút mic. Gọi lại khi token sắp hết hạn hoặc kết nối bị đóng.
- Lỗi: `401 UNAUTHENTICATED`, `403 FORBIDDEN` (không ở trong phòng), `404 ROOM_NOT_FOUND`, `503 RTC_UNAVAILABLE` (chưa cấu hình LiveKit; FE hiện "chưa có voice", game vẫn chơi được).
- Cấu hình BE: biến môi trường `LIVEKIT_URL` (`wss://…livekit.cloud`; BE tự suy ra `https://…` cho server API), `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`. Không commit secret (`.env` đã nằm trong `.gitignore`).
- Ma trận quyền theo pha: `GAME_RULES.md` §5 và `infra/README.md` §2.

### `POST /rooms/{code}/mute` (chỉ chủ phòng, phòng `LOBBY`)
Body `{ "playerId": "<userId>" }` → `204`. BE server-mute (LiveKit `MutePublishedTrack`) mọi track mic đang bật của người đó ở kênh chung. Người đó tự bật lại được (không đổi quyền `canPublish`). Người chưa vào voice thì không có gì để tắt, vẫn `204`. Không có sự kiện STOMP: mọi client thấy mic tắt qua sự kiện `TrackMuted` của livekit-client.
- Lỗi: `403 FORBIDDEN` (không phải chủ phòng), `404 ROOM_NOT_FOUND`, `409 GAME_IN_PROGRESS` (đang có ván), `409 PLAYER_NOT_IN_ROOM`, `400 VALIDATION_FAILED` (thiếu `playerId`), `503 RTC_UNAVAILABLE` (chưa cấu hình LiveKit hoặc không gọi được LiveKit).

## Ngoài MVP
- `POST /rooms/{code}/invites` — mời qua email (MVP chỉ copy link/mã).
- `GET /me/games` — lịch sử ván (Kam: để sau).
- Đổi mật khẩu/tên phòng sau khi tạo.

## Hệ thống
`GET /actuator/health` — public.
