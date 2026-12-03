# Luật chơi MVP và state machine

## 0. Quyết định đã chốt (QA căn theo bảng này)

| Câu hỏi | Chốt |
|---|---|
| Bộ vai | **Dân, Sói, Tiên tri, Bảo vệ** (chốt từ đầu) + **Thợ săn, Sói nguyền, Phù thủy, Pháp sư câm lặng** (Kam thêm 03/12; Pháp sư thay Thám tử, Thám tử thay Kị sĩ). Khả năng xem §1. |
| Chia vai | Host chọn trong LOBBY: **hệ thống tự chia** (`AUTO`, mặc định) hoặc **người chơi tự lật thẻ** (`PICK`). Xem §2.1. |
| Bỏ phiếu hoà | **Không ai bị loại.** Phiếu trắng nhiều nhất cũng không ai bị loại. |
| Sói chọn hoà | Không ai bị giết đêm đó. |
| Mất kết nối | **Không tự động chết.** Vẫn ở trong ván, không hành động = bỏ lượt. |
| Lộ vai khi bị loại (bầu hoặc bị giết) | **Có, mặc định bật** (`revealRoleOnDeath = true`), host tắt được trong LOBBY. Hết ván luôn lộ toàn bộ. |
| Rời phòng giữa ván | Coi như chết (`LEFT`), lộ vai theo cùng cài đặt. **Được vào lại** phòng, nhưng chỉ làm khán giả đã chết. |
| Quản trò | Host chọn trước khi bắt đầu: **một người trong phòng**, **bốc thăm** (`RANDOM`) hoặc **Tự động** (`AUTO`, mặc định: hệ thống làm quản trò, nói chuyện với người chơi bằng chữ). Quản trò không cần là host. Quản trò là người thì không nhận vai, không chơi. |
| Host | Host được chơi như người thường (trừ khi chính host được chọn làm quản trò). |
| Media | **Chỉ voice + ảnh đại diện.** Không có video ở MVP. |
| Tiên tri | Soi **1 người mỗi đêm**. |
| Kiểm tra thắng thua | **Vào cuối pha** (khi pha kết thúc), không kiểm tra ngay lúc có người chết. |
| Mời bạn | **Chỉ copy link hoặc mã phòng** (người dùng tự gửi qua mạng xã hội). Gửi email: sau MVP. |
| Đăng nhập Google | Tạm dùng **mock** (bật bằng cờ cấu hình) cho tới khi có Google Client ID thật. |
| Bảo vệ | Được tự bảo vệ; không bảo vệ cùng người 2 đêm liên tiếp. (Trước đây gọi là Bác sĩ/`DOCTOR`.) |

## 1. Vai trò

| Vai | Phe | Khả năng |
|---|---|---|
| Sói (`WEREWOLF`) | Sói | Ban đêm cùng chọn 1 người để giết. Biết đồng bọn, nói với nhau ban đêm. |
| Sói nguyền (`CURSED_WOLF`) | Sói | Thức và chọn mục tiêu cùng bầy Sói. **Một lần mỗi ván**, thay vì giết, có thể *nguyền* mục tiêu của bầy: người đó không chết mà âm thầm thành Sói (`WEREWOLF`) từ đêm sau, biết đồng bọn, đổi sang phe Sói. Nếu mục tiêu được Bảo vệ hoặc Phù thủy cứu thì lời nguyền không có tác dụng và **không bị tính là đã dùng**. Tiên tri soi Sói nguyền hoặc người đã bị nguyền → "là Sói". |
| Tiên tri (`SEER`) | Dân | Mỗi đêm soi 1 người: biết người đó **có phải phe Sói hay không** (không biết vai cụ thể). Sói nguyền và người bị nguyền (kể cả trong chính đêm đó) đều ra **là Sói**. |
| Pháp sư câm lặng (`SILENCER`) | Dân | Mỗi đêm chọn 1 người (không phải mình) để **câm**: suốt ban ngày hôm sau (từ `DAY_ANNOUNCE` tới hết `VOTE_RESULT`) người đó bị server tắt mic, không nói được, và **không được bỏ phiếu** (Kam chốt 03/12). Cả phòng thấy ai bị câm trong `NIGHT_RESULT`. Không câm cùng một người 2 đêm liên tiếp (chỉ so với mục tiêu của **đêm ngay trước**; đêm trước bỏ lượt thì không có giới hạn nào). Không ảnh hưởng kênh Sói ban đêm. Pháp sư chết trong đêm thì lời câm đêm đó vẫn có hiệu lực. |
| Bảo vệ (`BODYGUARD`) | Dân | Mỗi đêm bảo vệ 1 người (có thể là mình) khỏi bị Sói giết. Không bảo vệ cùng một người 2 đêm liên tiếp (chỉ so với đêm ngay trước, giống Pháp sư). Không chặn được bình độc của Phù thủy. |
| Phù thủy (`WITCH`) | Dân | Có **1 bình cứu** và **1 bình độc** cho cả ván. Mỗi đêm, sau khi bầy Sói chốt, được biết ai bị cắn và có thể: dùng bình cứu cho người đó, và/hoặc dùng bình độc giết 1 người bất kỳ. Dùng được cả hai trong cùng một đêm. **Được tự cứu mình.** Phù thủy luôn thấy mục tiêu của bầy Sói, kể cả khi người đó đã được Bảo vệ (không biết việc bảo vệ); dùng bình cứu là **mất bình**, dù người đó vốn đã an toàn. |
| Thợ săn (`HUNTER`) | Dân | Khi chết (bị cắn, bị treo, hoặc trúng độc), được **bắn 1 người** còn sống, người đó chết ngay. Không chọn trong thời gian cho phép = không bắn. Bị nguyền thành Sói thì mất khả năng này. |
| Dân (`VILLAGER`) | Dân | Không có. |

Phe Sói = `WEREWOLF` + `CURSED_WOLF` (kể cả người bị nguyền). Mọi chỗ "số Sói" trong tài liệu này đều đếm cả phe Sói.

### 1.1 Quản trò (narrator)

| Chế độ | Ai | Ghi chú |
|---|---|---|
| `AUTO` (mặc định) | Hệ thống | Gửi lời dẫn bằng chữ qua sự kiện `NARRATOR_MESSAGE`. Voice của hệ thống: sau MVP. |
| `PLAYER` | Một thành viên host chỉ định | Không nhận vai. Thấy toàn bộ vai và lựa chọn ban đêm theo thời gian thực. Nói/nghe được mọi lúc, kể cả kênh Sói ban đêm. Được kết thúc sớm pha đang chạy (`ADVANCE_PHASE`). |
| `RANDOM` | Bốc thăm một thành viên lúc bắt đầu | Như `PLAYER`. |

- Hệ thống **luôn** gửi `NARRATOR_MESSAGE` ở mọi chế độ, để ai cũng theo dõi được diễn biến bằng chữ.
- Quản trò là người mà rời phòng giữa ván → ván tiếp tục với quản trò `AUTO`.
- Chế độ `AUTO`: host giữ quyền `SKIP_DISCUSSION`. Chế độ có người: quyền này thuộc quản trò.

Ngoài phạm vi hiện tại: Cupid, Già làng, Kẻ ngốc... Engine thiết kế để thêm vai bằng một class mới (`RoleBehavior`), không sửa state machine.

## 2. Phân vai theo số người

`n` = số **người chơi** (không tính quản trò là người). Phe Sói = `floor(n / 4)`. Phân ngẫu nhiên bằng `SecureRandom`.

Bộ vai mặc định theo số người:

| Số người | Phe Sói | Tiên tri | Bảo vệ | Phù thủy | Thợ săn | Pháp sư | Dân |
|---|---|---|---|---|---|---|---|
| 8 | 2 Sói | 1 | 1 | 1 | – | – | 3 |
| 9–11 | 2 Sói | 1 | 1 | 1 | 1 | – | 3–5 |
| 12–15 | 2 Sói + 1 Sói nguyền | 1 | 1 | 1 | 1 | 1 | 4–7 |
| 16–19 | 3 Sói + 1 Sói nguyền | 1 | 1 | 1 | 1 | 1 | 7–10 |
| 20 | 4 Sói + 1 Sói nguyền | 1 | 1 | 1 | 1 | 1 | 10 |

Host được bật/tắt từng vai đặc biệt trong LOBBY (vai bị tắt thành Dân, số Sói giữ nguyên).

### 2.1 Cách chia vai (`settings.roleDealing`)

| Chế độ | Diễn ra thế nào |
|---|---|
| `AUTO` (mặc định) | Bắt đầu ván, hệ thống xáo bộ thẻ và chia mỗi người 1 thẻ, rồi vào `ROLE_REVEAL`. |
| `PICK` | Bắt đầu ván vào pha `ROLE_PICK` (30s): mọi người thấy một hàng thẻ úp, số thẻ = số người chơi. Mỗi người bấm chọn 1 thẻ chưa ai lấy (ai bấm trước được trước) và lật để xem vai của mình. Người khác chỉ thấy thẻ đó đã có người lấy, không thấy vai. Hết giờ mà ai chưa chọn thì hệ thống chia ngẫu nhiên thẻ còn lại. Sau đó vào `ROLE_REVEAL`. |

Ở cả hai chế độ, bộ thẻ được xáo phía server; vị trí thẻ úp không tiết lộ gì về vai.

Quy tắc của `PICK` (server quyết định, client chỉ gửi ý định):
- Mỗi người chơi lấy **đúng 1 thẻ**, không đổi được sau khi đã lấy. Quản trò là người không lấy thẻ.
- Hai người bấm cùng một thẻ: xử lý tuần tự trong lock của phòng, **ai tới server trước được**. Người sau nhận lỗi `CARD_TAKEN` và chọn thẻ khác.
- Người đã lấy thẻ mà bấm lại → `ALREADY_PICKED`. `index` ngoài khoảng → `INVALID_TARGET`.
- Tất cả đã lấy thẻ → kết thúc `ROLE_PICK` sớm. Người mất kết nối được chia tự động khi hết giờ.
- Người vào lại sau khi rời (khán giả) không lấy thẻ.
- Rời phòng trong `ROLE_PICK`: người đó vẫn được tính trong bộ thẻ (chưa lấy thì hệ thống chia khi hết giờ), rồi bị coi là `LEFT` (đã chết) ngay khi vào `ROLE_REVEAL`, lộ vai theo `revealRoleOnDeath`. Thắng thua xét ở cuối pha như mọi khi.

### 2.2 Khi nào nhận thông tin vai

Ở cả hai chế độ, `ROLE_ASSIGNED` gửi lúc nhận thẻ (chế độ `PICK`: ngay khi lấy thẻ) **chỉ có vai**, không có đồng bọn. Khi vào `ROLE_REVEAL`, mọi người chơi nhận lại `ROLE_ASSIGNED` đầy đủ; phe Sói có thêm `teammates`. Như vậy trong `ROLE_PICK` không ai suy ra được thẻ còn lại.

## 3. State machine

```
           start (host, ≥8 người chơi)
 LOBBY ──────(ROLE_PICK 30s nếu PICK)──▶ ROLE_REVEAL (10s)
   ▲                                     │
   │                                     ▼
   │                         ┌────────▶ NIGHT (nightSeconds, hoặc sớm hơn khi mọi người có vai đã chọn)
   │                         │           │ resolve đêm
   │                         │           ▼
   │                         │      DAY_ANNOUNCE (8s) ── thắng? ──▶ ENDED
   │                         │           │
   │                         │           ▼
   │                         │      DAY_DISCUSSION (discussionSeconds; host có thể kết thúc sớm)
   │                         │           │
   │                         │           ▼
   │                         │      DAY_VOTE (voteSeconds, hoặc sớm khi mọi người được bầu đã bầu)
   │                         │           │ đếm phiếu
   │                         │           ▼
   │                         └────── VOTE_RESULT (8s) ── thắng? ──▶ ENDED
   │                                                                  │
   └──────────────────────────── (15s, phòng về LOBBY) ───────────────┘
```

- `day` bắt đầu từ 1 ở đêm đầu tiên và tăng khi bước sang `NIGHT` mới.
- Mọi chuyển pha do **server** quyết định (timer hoặc điều kiện "mọi người đã hành động"). Client không bao giờ yêu cầu đổi pha, trừ `SKIP_DISCUSSION` (host khi `AUTO`, hoặc quản trò) và `ADVANCE_PHASE` (chỉ quản trò là người).
- Mỗi chuyển pha: tăng `version` trong Redis → phát `PHASE_CHANGED` → `rtc` cập nhật quyền mic.

### 3.1 Giải quyết đêm (theo thứ tự)

Đêm có hai bước. Bước 1 (`NIGHT`): Sói (kể cả Sói nguyền), Tiên tri, Bảo vệ, Pháp sư câm lặng chọn cùng lúc. Bước 2 (`NIGHT_WITCH`, 20s): Phù thủy thấy ai bị cắn và quyết định. Bước 2 **luôn chạy** nếu ván có Phù thủy, kể cả khi Phù thủy đã chết hoặc hết bình, để không lộ thông tin.

1. **Mục tiêu sói**: lựa chọn cuối cùng của mỗi Sói còn sống, ai nhiều phiếu nhất. Hoà hoặc không Sói nào chọn → không ai bị cắn. Sói nguyền quyết định giết hay nguyền.
2. **Bảo vệ**: bảo vệ đúng mục tiêu → mục tiêu an toàn.
3. **Phù thủy**: bình cứu cứu mục tiêu bị cắn; bình độc giết người được chọn (Bảo vệ không chặn được).
4. **Nguyền**: mục tiêu bị nguyền và không được cứu → đổi vai thành Sói, không chết.
5. **Tiên tri**: gửi `SEER_RESULT` (kể cả nếu Tiên tri chết đêm đó). Kết quả tính theo vai **sau** bước nguyền.
6. **Pháp sư**: ghi người bị câm cho ban ngày sắp tới (người đó chết đêm nay thì không còn ý nghĩa).
7. Áp dụng cái chết → `NIGHT_RESULT` (kèm người bị câm).
8. Có Thợ săn vừa chết → pha `HUNTER_SHOT` (15s) trước khi sang pha tiếp theo.

Không chọn trước khi hết giờ = bỏ lượt.

`HUNTER_SHOT` cũng chạy sau `VOTE_RESULT` nếu người bị treo là Thợ săn. Người bị Thợ săn bắn chết luôn, không ai cứu được. Kiểm tra thắng thua sau `HUNTER_SHOT`.

### 3.2 Bỏ phiếu ban ngày
- Chỉ người sống và không bị câm được bầu. Được bầu trắng (`targetId: null`). Người bị câm vẫn có thể bị bầu loại.
- Người bị câm gửi `VOTE` → server từ chối với lỗi `PLAYER_SILENCED`. Họ không tính vào số người được bầu (`VOTE_PROGRESS.aliveCount`), không tính vào điều kiện kết thúc sớm, và không có trong `VOTE_RESULT.tally`. Không có ngưỡng đa số: chỉ so số phiếu giữa các phiếu đã bỏ (nhiều nhất bị loại, hoà → không ai).
- Người nhiều phiếu nhất bị loại. **Hoà hoặc phiếu trắng nhiều nhất → không ai bị loại.**
- Phiếu ẩn trong lúc bầu (chỉ có `VOTE_PROGRESS`), công khai trong `VOTE_RESULT`.

### 3.3 Điều kiện thắng (kiểm tra vào **cuối mỗi pha**)
Điều kiện được xét khi một pha kết thúc, trước khi sang pha tiếp theo. Trên thực tế chỉ có thể đổi sau `DAY_ANNOUNCE` (đã áp cái chết ban đêm), sau `VOTE_RESULT`, hoặc khi có người rời phòng (xét ở cuối pha đang chạy).
- Không còn sói sống → **Dân thắng**.
- Số sói sống ≥ số người sống không phải sói → **Sói thắng**.

## 4. Người chết, rời phòng, mất kết nối
- Người chết: ở lại xem, **luôn bị tắt mic**, không hành động, không bầu. Nghe được âm thanh ban ngày; ban đêm không nghe gì.
- Rời phòng giữa ván (`leave`): coi như chết, trạng thái `LEFT`, lộ vai nếu `revealRoleOnDeath`. Vào lại (`join`) trong lúc ván còn chạy → làm **khán giả đã chết** (quyền như người chết). Người chưa từng ở trong ván thì không vào được phòng `IN_GAME`.
- Mất kết nối WS: vẫn còn trong ván; không gửi action thì coi như bỏ lượt. Không tự loại người mất kết nối ở MVP.
- Host hoặc quản trò mất kết nối: ván vẫn chạy bằng timer.

## 5. Quy tắc âm thanh theo pha (LiveKit)

| Pha | Người sống (không phải sói) | Sói sống | Người chết / khán giả | Quản trò là người |
|---|---|---|---|---|
| LOBBY, ROLE_REVEAL, ENDED | nói + nghe tất cả | như dân | nói + nghe (LOBBY/ENDED) | nói + nghe |
| NIGHT | tắt mic, không nghe | nói + nghe **chỉ sói** | tắt mic, không nghe | nói + nghe ở cả hai kênh |
| DAY_* , VOTE_RESULT | nói + nghe (người bị câm: **tắt mic**, vẫn nghe) | nói + nghe (bị câm: tắt mic) | tắt mic, nghe | nói + nghe |

Sói nguyền ở kênh Sói như mọi Sói. Người bị nguyền vào kênh Sói từ đêm sau (nhận lại `ROLE_ASSIGNED` với vai mới và đồng bọn, rồi lấy token `wolfRoom`).

Hiện thực: kênh chung `room-{code}` + kênh Sói `room-{code}-wolves`, quyền đặt bởi server (chi tiết `infra/README.md` §2). Chỉ có audio; ảnh đại diện hiển thị thay video.

## 6. Dữ liệu live trong Redis (tham khảo cho BE)

```
room:{code}            STRING json Room { code, name, hostId, status, settings, members[{userId, displayName, avatarUrl, joinedAt}], publicSeq, createdAt } — thứ tự members = thứ tự vào, dùng để chuyển host
game:{code}            STRING json GameState { gameId, phase, day, endsAt, version, players[{id, seat, role, alive, status}], nightChoices, votes, bodyguardLastProtected, silencerLastTarget, silencedToday, witchPotions{heal, poison}, curseUsed, publicSeq }
user:{id}:room         STRING code — đảm bảo mỗi user một phòng
```
TTL: phòng `LOBBY` không hoạt động 2 giờ thì xoá. Khi `ENDED`, ghi `games` + `game_players` vào Postgres.
