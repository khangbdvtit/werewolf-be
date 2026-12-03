# WebSocket (STOMP) contract — v1

## Kết nối

- Endpoint: `wss://<be-host>/ws` (WebSocket thuần, không SockJS). Client gợi ý: `@stomp/stompjs`.
- Frame `CONNECT` phải có header `Authorization: Bearer <accessToken>`. Sai/thiếu → server trả `ERROR` và đóng.
- Heartbeat: `10000,10000`.
- Token hết hạn giữa chừng: kết nối hiện tại vẫn sống; khi nối lại thì dùng token mới.

## Đích (destinations)

| Hướng | Destination | Ý nghĩa |
|---|---|---|
| Subscribe | `/topic/rooms/{code}` | Sự kiện công khai của phòng. Chỉ thành viên mới subscribe được. |
| Subscribe | `/user/queue/events` | Sự kiện riêng cho user này (vai trò, kết quả soi, chat sói...). |
| Subscribe | `/user/queue/errors` | Lỗi khi xử lý action do user gửi. |
| Send | `/app/rooms/{code}/actions` | Mọi hành động trong ván. |
| Send | `/app/rooms/{code}/sync` | Xin snapshot đầy đủ (sau reconnect / hổng `seq`). |

> Thông tin bí mật **không bao giờ** đi qua `/topic`. Nhóm sói nhận tin của nhau qua `/user/queue/events` của từng con sói (server fan-out).

## Phong bì sự kiện (server → client)

```ts
type Envelope<T> = {
  type: string;       // xem bảng dưới
  roomCode: string;
  seq: number | null; // chỉ sự kiện công khai (/topic) có seq, tăng liên tục theo phòng; sự kiện riêng = null
  ts: string;         // ISO-8601
  payload: T;
};
```

Client giữ `lastSeq` (lấy từ `ROOM_SNAPSHOT.publicSeq`). Nhận sự kiện công khai có `seq > lastSeq + 1` → gọi `sync`. Sự kiện riêng bị lỡ cũng được bù lại vì snapshot chứa toàn bộ thông tin riêng của user (`me`).

## Hành động (client → server)

Gửi tới `/app/rooms/{code}/actions`:

```ts
type Action =
  | { type: "NIGHT_TARGET"; targetId: string | null }   // Sói/Tiên tri/Bác sĩ chọn mục tiêu; null = bỏ
  | { type: "VOTE"; targetId: string | null }           // Bỏ phiếu ban ngày; null = bỏ phiếu trắng
  | { type: "WOLF_CHAT"; text: string }                 // Chat text giữa sói ban đêm, ≤ 200 ký tự
  | { type: "SKIP_DISCUSSION" };                        // Host: kết thúc thảo luận sớm
```

Có thể đổi lựa chọn nhiều lần trước khi hết giờ; lựa chọn cuối cùng có hiệu lực. Server kiểm tra pha, vai, người còn sống, mục tiêu hợp lệ; sai thì gửi lỗi về `/user/queue/errors`:

```json
{ "code": "ACTION_NOT_ALLOWED", "message": "Not your turn", "actionType": "VOTE" }
```

Mã lỗi: `ACTION_NOT_ALLOWED`, `INVALID_TARGET`, `PHASE_MISMATCH`, `PLAYER_DEAD`, `NOT_HOST`.

## Sự kiện công khai — `/topic/rooms/{code}`

| type | payload | Khi nào |
|---|---|---|
| `PLAYER_JOINED` | `{ player }` | Có người vào phòng |
| `PLAYER_LEFT` | `{ playerId, newHostId? }` | Rời/bị kick |
| `PLAYER_CONNECTION` | `{ playerId, connected }` | Mất/có lại kết nối WS |
| `SETTINGS_UPDATED` | `{ settings }` | Host đổi cài đặt |
| `GAME_STARTED` | `{ gameId, players: [{id, displayName, seat}], roleCounts: {WEREWOLF: 2, SEER: 1, DOCTOR: 1, VILLAGER: 4} }` | Bắt đầu ván |
| `PHASE_CHANGED` | `{ phase, day, endsAt }` | Mỗi lần đổi pha (xem GAME_RULES.md) |
| `NIGHT_RESULT` | `{ day, deaths: [{playerId, role?}] }` | Sáng ra; `deaths` rỗng nếu không ai chết. `role` có nếu `revealRoleOnDeath` |
| `VOTE_PROGRESS` | `{ votedCount, aliveCount }` | Mỗi khi có người bỏ phiếu (không lộ ai bầu ai) |
| `VOTE_RESULT` | `{ day, tally: [{targetId, votes, voterIds}], eliminated: {playerId, role?} | null }` | Hết giờ bỏ phiếu. Phiếu công khai sau khi chốt |
| `GAME_ENDED` | `{ winner: "VILLAGERS" | "WEREWOLVES", roles: [{playerId, role, alive}] }` | Kết thúc ván, lộ toàn bộ vai |

## Sự kiện riêng — `/user/queue/events`

| type | payload | Gửi cho |
|---|---|---|
| `ROLE_ASSIGNED` | `{ role, teammates?: string[] }` | Mỗi người; sói nhận thêm danh sách đồng bọn |
| `NIGHT_ACTION_REQUIRED` | `{ role, candidates: string[], endsAt, constraints? }` | Người có hành động đêm. Bác sĩ: `constraints.cannotProtect` |
| `WOLF_TARGETS` | `{ choices: [{wolfId, targetId}] }` | Các sói, mỗi khi một sói đổi mục tiêu |
| `WOLF_CHAT` | `{ fromId, text }` | Các sói |
| `SEER_RESULT` | `{ targetId, isWerewolf }` | Tiên tri, đầu buổi sáng |
| `ACTION_ACK` | `{ actionType, targetId }` | Người vừa gửi action hợp lệ |
| `ROOM_SNAPSHOT` | xem dưới | Trả lời `sync` |

```ts
type RoomSnapshot = {
  room: RoomDetail;                 // như REST
  publicSeq: number;
  game: null | {
    gameId: string;
    phase: Phase; day: number; endsAt: string | null;
    players: { id: string; seat: number; alive: boolean; revealedRole?: Role }[];
    me: { role: Role; alive: boolean; teammates?: string[]; currentChoice?: string | null; seerHistory?: {targetId: string; isWerewolf: boolean}[] };
    votes?: { votedCount: number; aliveCount: number };
  };
};
```

## Kiểu enum

```ts
type Role  = "WEREWOLF" | "SEER" | "DOCTOR" | "VILLAGER";
type Phase = "ROLE_REVEAL" | "NIGHT" | "DAY_ANNOUNCE" | "DAY_DISCUSSION" | "DAY_VOTE" | "VOTE_RESULT" | "ENDED";
```
