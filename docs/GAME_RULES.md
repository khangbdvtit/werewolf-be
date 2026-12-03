# Luật chơi MVP và state machine

## 0. Quyết định đã chốt (QA căn theo bảng này)

| Câu hỏi | Chốt |
|---|---|
| Bộ vai MVP | **Dân, Sói, Tiên tri, Bác sĩ** (`DOCTOR`, chính là "Bảo vệ/Bodyguard" trong đề xuất). **Phù thủy và Thợ săn để sau MVP.** |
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
| Bác sĩ | Được tự bảo vệ; không bảo vệ cùng người 2 đêm liên tiếp. |

## 1. Vai trò MVP

| Vai | Phe | Hành động đêm |
|---|---|---|
| Sói (`WEREWOLF`) | Sói | Cùng chọn 1 người để giết. Biết đồng bọn, chat/nói với nhau ban đêm. |
| Tiên tri (`SEER`) | Dân | Soi 1 người: biết có phải Sói hay không. |
| Bác sĩ (`DOCTOR`) | Dân | Bảo vệ 1 người (có thể là mình) khỏi bị Sói giết. Không được bảo vệ cùng một người 2 đêm liên tiếp. |
| Dân (`VILLAGER`) | Dân | Không có. |

### 1.1 Quản trò (narrator)

| Chế độ | Ai | Ghi chú |
|---|---|---|
| `AUTO` (mặc định) | Hệ thống | Gửi lời dẫn bằng chữ qua sự kiện `NARRATOR_MESSAGE`. Voice của hệ thống: sau MVP. |
| `PLAYER` | Một thành viên host chỉ định | Không nhận vai. Thấy toàn bộ vai và lựa chọn ban đêm theo thời gian thực. Nói/nghe được mọi lúc, kể cả kênh Sói ban đêm. Được kết thúc sớm pha đang chạy (`ADVANCE_PHASE`). |
| `RANDOM` | Bốc thăm một thành viên lúc bắt đầu | Như `PLAYER`. |

- Hệ thống **luôn** gửi `NARRATOR_MESSAGE` ở mọi chế độ, để ai cũng theo dõi được diễn biến bằng chữ.
- Quản trò là người mà rời phòng giữa ván → ván tiếp tục với quản trò `AUTO`.
- Chế độ `AUTO`: host giữ quyền `SKIP_DISCUSSION`. Chế độ có người: quyền này thuộc quản trò.

Ngoài MVP: Thợ săn, Phù thủy, Cupid, Già làng... Engine thiết kế để thêm vai bằng một class mới (`RoleBehavior`), không sửa state machine.

## 2. Phân vai theo số người

`n` = số **người chơi** (không tính quản trò là người). `wolves = floor(n / 4)`, 1 Tiên tri, 1 Bác sĩ, còn lại là Dân. Phân ngẫu nhiên bằng `SecureRandom`.

| Số người | Sói | Tiên tri | Bác sĩ | Dân |
|---|---|---|---|---|
| 8 | 2 | 1 | 1 | 4 |
| 9–11 | 2 | 1 | 1 | 5–7 |
| 12–15 | 3 | 1 | 1 | 7–10 |
| 16–19 | 4 | 1 | 1 | 10–13 |
| 20 | 5 | 1 | 1 | 13 |

(Host tuỳ chỉnh số vai: sau MVP.)

## 3. State machine

```
           start (host, ≥8 người chơi)
 LOBBY ───────────────────────────▶ ROLE_REVEAL (10s)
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
   │                         │      DAY_VOTE (voteSeconds, hoặc sớm khi mọi người sống đã bầu)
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
1. **Mục tiêu sói**: lấy lựa chọn cuối cùng của mỗi sói còn sống, chọn người được nhiều phiếu nhất. Hoà hoặc không sói nào chọn → không ai bị giết.
2. **Bác sĩ**: nếu bảo vệ đúng mục tiêu sói → mục tiêu sống.
3. **Tiên tri**: gửi `SEER_RESULT` (dù Tiên tri có bị giết đêm đó thì kết quả vẫn được gửi trước khi chết — đơn giản cho MVP).
4. Áp dụng cái chết → `NIGHT_RESULT`.

Không chọn mục tiêu trước khi hết giờ = bỏ lượt.

### 3.2 Bỏ phiếu ban ngày
- Chỉ người sống bầu. Được bầu trắng (`targetId: null`).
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
| DAY_* , VOTE_RESULT | nói + nghe | nói + nghe | tắt mic, nghe | nói + nghe |

Hiện thực: kênh chung `room-{code}` + kênh Sói `room-{code}-wolves`, quyền đặt bởi server (chi tiết `infra/README.md` §2). Chỉ có audio; ảnh đại diện hiển thị thay video.

## 6. Dữ liệu live trong Redis (tham khảo cho BE)

```
room:{code}            STRING json Room { code, name, hostId, status, settings, members[{userId, displayName, avatarUrl, joinedAt}], publicSeq, createdAt } — thứ tự members = thứ tự vào, dùng để chuyển host
game:{code}            STRING json GameState { gameId, phase, day, endsAt, version, players[{id, seat, role, alive, status}], nightChoices, votes, doctorLastProtected, publicSeq }
user:{id}:room         STRING code — đảm bảo mỗi user một phòng
```
TTL: phòng `LOBBY` không hoạt động 2 giờ thì xoá. Khi `ENDED`, ghi `games` + `game_players` vào Postgres.
