# Luật chơi MVP và state machine

## 0. Quyết định đã chốt (QA căn theo bảng này)

| Câu hỏi | Chốt |
|---|---|
| Số lượng vai | Host tự chọn số lượng từng vai khi tạo phòng/trong LOBBY (§2). |
| Luồng màn hình | Tạo phòng (tên, mật khẩu) → **màn hình phân vai** (host chọn số lượng vai, mọi người chờ ở đây = LOBBY) → host bấm **Bắt đầu** → màn hình chơi, lưới thẻ úp để lật (`PICK`, mặc định; `AUTO` vẫn chọn được). Lưới thẻ: 1 cột từ 320px, rồi 2, 3, 4 cột (FE/Designer). |
| Thời gian pha (mặc định) | Đêm **45s**, thảo luận **3 phút**, bỏ phiếu **60s**; host chỉnh được trong LOBBY. |
| Phòng | Tên phòng **bắt buộc**, mật khẩu **tuỳ chọn** (vào phòng phải nhập đúng). |
| Ảnh đại diện | Lấy từ Google; khách dùng **ảnh mặc định**. |
| Chat chữ | Có chat chữ (§4.1). Người bị câm không chat được. |
| Khán giả | Ai vào khi ván đã bắt đầu thành **khán giả** (§4.2). |
| Lịch sử ván | Để sau. |
| Bộ vai | **Dân, Sói, Tiên tri, Bảo vệ** (chốt từ đầu) + **Thợ săn, Sói nguyền, Phù thủy, Pháp sư câm lặng** (Kam thêm 03/12; Pháp sư thay Thám tử, Thám tử thay Kị sĩ). Khả năng xem §1. |
| Chia vai | Host chọn trong LOBBY: **hệ thống tự chia** (`AUTO`, mặc định) hoặc **người chơi tự lật thẻ** (`PICK`). Xem §2.1. |
| Bỏ phiếu hoà | **Không ai bị loại.** Phiếu trắng nhiều nhất cũng không ai bị loại. |
| Sói chọn hoà | Không ai bị giết đêm đó. |
| Mất kết nối | **Không tự động chết.** Vẫn ở trong ván, không hành động = bỏ lượt. |
| Lộ vai khi bị loại (bầu hoặc bị giết) | **Có, mặc định bật** (`revealRoleOnDeath = true`), host tắt được trong LOBBY. Hết ván luôn lộ toàn bộ. |
| Rời phòng giữa ván | Coi như chết (`LEFT`), lộ vai theo cùng cài đặt. **Được vào lại** phòng, nhưng chỉ làm khán giả. |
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
| Pháp sư câm lặng (`SILENCER`) | Dân | Mỗi đêm chọn 1 người (không phải mình) để **câm**: suốt ban ngày hôm sau (từ `DAY_ANNOUNCE` tới hết `VOTE_RESULT`) người đó **không làm được gì** (Kam chốt 03/12): bị server tắt mic, không chat (mọi kênh), không bỏ phiếu, không dùng khả năng nào trong ngày đó (vd. Thợ săn bị treo trong ngày đó thì không được bắn; host bị câm không bấm được `SKIP_DISCUSSION`). Vẫn nghe, xem và được rời phòng. Cả phòng thấy ai bị câm trong `NIGHT_RESULT`. Không câm cùng một người 2 đêm liên tiếp (chỉ so với mục tiêu của **đêm ngay trước**; đêm trước bỏ lượt thì không có giới hạn nào). Không ảnh hưởng kênh Sói ban đêm. Pháp sư chết trong đêm thì lời câm đêm đó vẫn có hiệu lực. |
| Bảo vệ (`BODYGUARD`) | Dân | Mỗi đêm bảo vệ 1 người (có thể là mình) khỏi bị Sói giết. Không bảo vệ cùng một người 2 đêm liên tiếp (chỉ so với đêm ngay trước, giống Pháp sư). Không chặn được bình độc của Phù thủy. |
| Phù thủy (`WITCH`) | Dân | Có **1 bình cứu** và **1 bình độc** cho cả ván. Mỗi đêm, sau khi bầy Sói chốt, được biết ai bị cắn và có thể: dùng bình cứu cho người đó, và/hoặc dùng bình độc giết 1 người bất kỳ. Dùng được cả hai trong cùng một đêm. **Được tự cứu mình.** Phù thủy luôn thấy mục tiêu của bầy Sói, kể cả khi người đó đã được Bảo vệ (không biết việc bảo vệ); dùng bình cứu là **mất bình**, dù người đó vốn đã an toàn. |
| Thợ săn (`HUNTER`) | Dân | Khi chết (bị cắn, bị treo, hoặc trúng độc), được **bắn 1 người** còn sống, người đó chết ngay. Không chọn trong thời gian cho phép = không bắn. Bị nguyền thành Sói thì mất khả năng này. |
| Dân (`VILLAGER`) | Dân | Không có. |

Phe Sói = `WEREWOLF` + `CURSED_WOLF` (kể cả người bị nguyền). Mọi chỗ "số Sói" trong tài liệu này đều đếm cả phe Sói.

### 1.1 Quản trò (narrator)

| Chế độ | Ai | Ghi chú |
|---|---|---|
| `AUTO` (mặc định) | Hệ thống | Gửi lời dẫn bằng chữ qua sự kiện `NARRATOR_MESSAGE`. FE hiện từng chữ/ký tự (hiệu ứng gõ) trong một dòng **dưới danh sách thẻ** ở màn hình chính. Voice của hệ thống: sau MVP. |
| `PLAYER` | Một thành viên host chỉ định | Không nhận vai. Thấy toàn bộ vai và lựa chọn ban đêm theo thời gian thực. Nói/nghe được mọi lúc, kể cả kênh Sói ban đêm. Được kết thúc sớm pha đang chạy (`ADVANCE_PHASE`). |
| `RANDOM` | Bốc thăm một thành viên lúc bắt đầu | Như `PLAYER`. |

- Hệ thống **luôn** gửi `NARRATOR_MESSAGE` ở mọi chế độ, để ai cũng theo dõi được diễn biến bằng chữ.
- Quản trò là người mà rời phòng giữa ván → ván tiếp tục với quản trò `AUTO`.
- Chế độ `AUTO`: host giữ quyền `SKIP_DISCUSSION`. Chế độ có người: quyền này thuộc quản trò.

Ngoài phạm vi hiện tại: Cupid, Già làng, Kẻ ngốc... Engine thiết kế để thêm vai bằng một class mới (`RoleBehavior`), không sửa state machine.

## 2. Số lượng vai (host chọn)

Host đặt số lượng từng vai trong LOBBY (`settings.roleCounts`, Kam chốt 03/12):

| Vai | Tối thiểu | Tối đa |
|---|---|---|
| Sói (`WEREWOLF`) | 1 | không giới hạn |
| Dân (`VILLAGER`) | 1 | không giới hạn |
| Sói nguyền (`CURSED_WOLF`) | 0 | 1 (tính riêng, không nằm trong số Sói) |
| Tiên tri, Bảo vệ, Phù thủy, Thợ săn, Pháp sư câm lặng | 0 | 1 mỗi vai |

Ràng buộc kiểm tra mỗi lần host lưu:
- Tổng số thẻ ≤ `maxPlayers`.
- Phe Sói (Sói + Sói nguyền) **ít hơn số người chơi**. Vì luôn có ít nhất 1 Dân nên điều này luôn đúng khi tổng thẻ = số người chơi; không còn luật "ít hơn một nửa" (Kam bỏ 03/12).

Kiểm tra khi bấm bắt đầu: **tổng số thẻ = số người chơi** (không tính quản trò là người và khán giả), nếu không → `409 ROLE_COUNT_MISMATCH`.

Mặc định khi tạo phòng: 2 Sói, 1 Tiên tri, 1 Bảo vệ, 1 Phù thủy, 3 Dân (8 thẻ). Phân thẻ ngẫu nhiên bằng `SecureRandom`.

### 2.1 Cách chia vai (`settings.roleDealing`)

| Chế độ | Diễn ra thế nào |
|---|---|
| `AUTO` | Bắt đầu ván, hệ thống xáo bộ thẻ và chia mỗi người 1 thẻ, rồi vào `ROLE_REVEAL`. |
| `PICK` (mặc định) | Bắt đầu ván vào pha `ROLE_PICK` (30s): mọi người thấy một lưới thẻ úp, số thẻ = số người chơi. Mỗi người bấm chọn 1 thẻ chưa ai lấy (ai bấm trước được trước) và lật để xem vai của mình. Người khác chỉ thấy thẻ đó đã có người lấy, không thấy vai. Hết giờ mà ai chưa chọn thì hệ thống chia ngẫu nhiên thẻ còn lại. Sau đó vào `ROLE_REVEAL`. |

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
- Rời phòng giữa ván (`leave`): coi như chết, trạng thái `LEFT`, lộ vai nếu `revealRoleOnDeath`. Vào lại (`join`) trong lúc ván còn chạy → làm khán giả (§4.2).

- Mất kết nối WS: vẫn còn trong ván; không gửi action thì coi như bỏ lượt. Không tự loại người mất kết nối ở MVP.
- Host hoặc quản trò mất kết nối: ván vẫn chạy bằng timer.

### 4.1 Chat chữ

Gửi qua STOMP `/app/rooms/{code}/chat`, tối đa 200 ký tự, phát cho cả phòng bằng sự kiện `CHAT_MESSAGE`. Không lưu lịch sử (vào sau không thấy tin cũ).

| Lúc | Ai được chat |
|---|---|
| LOBBY, ENDED | Mọi thành viên |
| Ban ngày (`DAY_*`, `VOTE_RESULT`) | Người chơi còn sống và **không bị câm**, quản trò là người. Kênh `SPECTATOR`: khán giả, người chết, quản trò là người (người bị câm cũng không chat kênh này) |
| Ban đêm và các pha còn lại | Không ai (Sói dùng `WOLF_CHAT` riêng) |

Trong ván, người chết và khán giả đọc được chat chung nhưng không gửi vào đó. Họ có **kênh chat khán giả** riêng (`channel: "SPECTATOR"`, dùng được ở mọi pha), chỉ người chết, khán giả và quản trò là người đọc được, người chơi còn sống không thấy. Gửi khi không được phép → lỗi `CHAT_NOT_ALLOWED`.

### 4.2 Khán giả

- Ai vào phòng khi ván đã bắt đầu (kể cả người vừa rời ván rồi vào lại) thành **khán giả**. Mật khẩu phòng vẫn áp dụng. Khán giả không tính vào `maxPlayers`, tối đa 20 khán giả mỗi phòng (`ROOM_FULL` nếu vượt).
- Khán giả thấy **đầy đủ thông tin** (Kam chốt 03/12): vai của mọi người chơi ngay từ khi vào, lựa chọn ban đêm, người bị câm, cùng mọi thứ công khai. Nhận qua `SPECTATOR_VIEW` (giống `NARRATOR_VIEW`).
- Để không lộ cho người chơi: khán giả **luôn tắt mic** và chỉ chat trong kênh khán giả (`SPECTATOR`); người chơi còn sống không bao giờ nhận kênh này. Người chết cũng ở kênh khán giả nhưng **không** nhận `SPECTATOR_VIEW` (vẫn chỉ thấy thông tin công khai).
- Khán giả nghe: như người chết (nghe ban ngày, không nghe ban đêm).
- Khi ván kết thúc và phòng về LOBBY, khán giả thành thành viên bình thường nếu còn chỗ (theo thứ tự vào), người còn lại vẫn là khán giả.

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
game:{code}            STRING json GameState (game/GameState.java): phase, day, endsAt, version, players[{id, seat, role, alive, left, revealedRole}], deck/cardOwners, nightChoices, votes, bodyguardLast, silencerLast, silencedToday, healUsed/poisonUsed, curseUsed, hunterQueue, winner
user:{id}:room         STRING code — đảm bảo mỗi user một phòng
pwfail:{code}:{userId} STRING số lần sai mật khẩu, TTL 30s
```
TTL: phòng `LOBBY` không hoạt động 2 giờ thì xoá. Lưu lịch sử ván vào Postgres: để sau (Kam).
