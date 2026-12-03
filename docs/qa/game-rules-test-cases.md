# Test case luật chơi

Áp dụng cho **game engine ở BE**. Mỗi case có ID; test tự động đặt tên theo ID (vd `GR_VOTE_03_abstain_majority_no_elimination`).

**Nguồn luật: [`docs/GAME_RULES.md`](../GAME_RULES.md) (§0 là các quyết định đã chốt).** Khi luật đổi, sửa GAME_RULES trước, rồi file này, rồi test.

Tóm tắt luật MVP dùng để viết case dưới đây:
- Vai: Dân (`VILLAGER`), Sói (`WEREWOLF`), Tiên tri (`SEER`), Bác sĩ (`DOCTOR`).
- Số sói `floor(n/4)`: 8–11 → 2, 12–15 → 3, 16–19 → 4, 20 → 5. Luôn 1 Tiên tri, 1 Bác sĩ, còn lại là Dân.
- Pha: `LOBBY → ROLE_REVEAL → NIGHT → DAY_ANNOUNCE → DAY_DISCUSSION → DAY_VOTE → VOTE_RESULT → NIGHT…`, kết thúc ở `ENDED` (15 s sau về `LOBBY`).
- Đêm: Sói hoà hoặc không chọn → không ai chết. Bác sĩ được tự bảo vệ, không bảo vệ cùng người 2 đêm liên tiếp. Tiên tri vẫn nhận kết quả dù bị giết đêm đó.
- Bỏ phiếu: được bầu trắng; hoà hoặc phiếu trắng nhiều nhất → không ai bị loại. Phiếu ẩn khi bầu, công khai ở `VOTE_RESULT`.
- Lộ vai khi chết theo `revealRoleOnDeath` (mặc định bật, host tắt được ở LOBBY). Hết ván luôn lộ toàn bộ.
- Mất kết nối không tự chết (không hành động = bỏ lượt). Rời ván = chết (`LEFT`).
- Thắng: kiểm sau `NIGHT_RESULT` và sau `VOTE_RESULT`. Hết sói → Dân thắng; sói ≥ người không phải sói → Sói thắng.

> Phân vai dùng `SecureRandom` ở production. Để test tất định, engine cần nhận `RandomGenerator` qua constructor (test truyền generator có seed).

## 1. Bắt đầu & phân vai (GR_SETUP)

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_SETUP_01 | Bắt đầu với 7 người | Bị từ chối, phòng vẫn ở `LOBBY` |
| GR_SETUP_02 | Người không phải host gửi lệnh bắt đầu | Bị từ chối |
| GR_SETUP_03 | 8, 11, 12, 15, 16, 19, 20 người (biên) | Sói = 2, 2, 3, 3, 4, 4, 5; đúng 1 Tiên tri, 1 Bác sĩ; tổng vai = số người |
| GR_SETUP_04 | Cùng generator có seed → cùng phân vai; chạy 10.000 lần với random thật | Mỗi ghế có xác suất làm sói trong ±2% kỳ vọng |
| GR_SETUP_05 | Payload `ROLE_REVEAL` tới mỗi người | Chỉ có vai của mình; sói thấy thêm danh sách sói khác; không ai khác nhận vai |
| GR_SETUP_06 | Gửi lệnh bắt đầu 2 lần liên tiếp (double-click) | Chỉ 1 ván được tạo |
| GR_SETUP_07 | Host đổi `revealRoleOnDeath` khi đang ở `LOBBY` / khi ván đang chạy | Hợp lệ / bị từ chối |
| GR_SETUP_08 | `ROLE_REVEAL` hết 10 s | Tự chuyển sang `NIGHT`, `day = 1` |

## 2. Hành động vai trò (GR_ROLE)

### Sói
| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_ROLE_WW_01 | Các sói thống nhất chọn A | A chết ở `NIGHT_RESULT` |
| GR_ROLE_WW_02 | 2 sói chọn 2 người khác nhau (hoà) | Không ai chết |
| GR_ROLE_WW_03 | Không sói nào chọn trước hết giờ | Không ai chết |
| GR_ROLE_WW_04 | 3 sói: 2 chọn A, 1 chọn B | A chết (đa số) |
| GR_ROLE_WW_05 | Sói chọn đồng đội sói | Bị từ chối |
| GR_ROLE_WW_06 | Sói chọn người đã chết / `LEFT` | Bị từ chối |
| GR_ROLE_WW_07 | Sói đổi lựa chọn trước khi hết giờ | Lựa chọn cuối cùng được tính |
| GR_ROLE_WW_08 | Sói gửi hành động ban ngày | Bị từ chối |
| GR_ROLE_WW_09 | Sói đã chết gửi lựa chọn | Bị từ chối, không ảnh hưởng đa số |

### Tiên tri
| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_ROLE_SEER_01 | Soi một sói | Chỉ Tiên tri nhận `SEER_RESULT` "là Sói" |
| GR_ROLE_SEER_02 | Soi Dân / Bác sĩ | Nhận "không phải Sói" (không lộ vai cụ thể) |
| GR_ROLE_SEER_03 | Soi 2 lần trong 1 đêm | Lần 2 bị từ chối (hoặc thay thế lần 1 trước khi resolve — chốt với BE, test theo hành vi đã chốt) |
| GR_ROLE_SEER_04 | Soi chính mình / người chết | Bị từ chối |
| GR_ROLE_SEER_05 | Tiên tri bị giết đêm đó | Vẫn nhận `SEER_RESULT` trước `NIGHT_RESULT` |

### Bác sĩ
| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_ROLE_DOC_01 | Bảo vệ A, sói chọn A | A sống; `NIGHT_RESULT` báo không ai chết |
| GR_ROLE_DOC_02 | Bảo vệ A 2 đêm liên tiếp | Đêm 2 bị từ chối |
| GR_ROLE_DOC_03 | Bảo vệ A, đêm sau B, đêm sau nữa A | Hợp lệ |
| GR_ROLE_DOC_04 | Tự bảo vệ, sói chọn Bác sĩ | Bác sĩ sống |
| GR_ROLE_DOC_05 | Tự bảo vệ 2 đêm liên tiếp | Đêm 2 bị từ chối |
| GR_ROLE_DOC_06 | Đêm trước không bảo vệ ai (bỏ lượt), đêm nay bảo vệ người của 2 đêm trước | Hợp lệ (`doctorLastProtected` tính theo đêm liền trước) |
| GR_ROLE_DOC_07 | Bảo vệ B, sói chọn A | A chết |

### Chung
| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_ROLE_GEN_01 | Dân gửi bất kỳ hành động đêm nào | Bị từ chối |
| GR_ROLE_GEN_02 | Gửi hành động của vai khác (giả mạo payload) | Bị từ chối, ghi log cảnh báo |
| GR_ROLE_GEN_03 | Hành động gửi sau khi pha đã chuyển (trễ mạng, `version` cũ) | Bị từ chối, không ảnh hưởng pha mới |
| GR_ROLE_GEN_04 | Người có vai không hành động trước hết giờ | Bỏ lượt, đêm vẫn kết thúc |
| GR_ROLE_GEN_05 | Mọi người có vai (sói, Tiên tri, Bác sĩ còn sống) đã chọn | Đêm kết thúc sớm; event gửi cho người khác không cho biết ai đã chọn |
| GR_ROLE_GEN_06 | Đêm kết thúc sớm khi Tiên tri/Bác sĩ đã chết | Không chờ vai đã chết (không treo đêm tới hết giờ vô ích, không lộ vai đã chết qua thời gian chờ — chốt với BE nếu muốn luôn chờ đủ giờ) |

## 3. Pha ban ngày & bỏ phiếu (GR_DAY, GR_VOTE)

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_DAY_01 | `DAY_ANNOUNCE` | Kéo dài 8 s, công bố người chết; lộ vai nếu `revealRoleOnDeath` |
| GR_DAY_02 | Host gửi `SKIP_DISCUSSION` trong `DAY_DISCUSSION` | Sang `DAY_VOTE` ngay |
| GR_DAY_03 | Người không phải host gửi `SKIP_DISCUSSION`, hoặc host gửi ở pha khác | Bị từ chối |
| GR_VOTE_01 | A nhận nhiều phiếu nhất | A bị loại; vai A lộ nếu `revealRoleOnDeath` |
| GR_VOTE_02 | Hoà phiếu cao nhất | Không ai bị loại |
| GR_VOTE_03 | Phiếu trắng nhiều nhất (vd 4 trắng, 3 cho A) | Không ai bị loại |
| GR_VOTE_04 | Phiếu trắng hoà với người nhiều phiếu nhất (vd 3 trắng, 3 cho A) | Không ai bị loại (chốt với BE; test theo hành vi đã chốt) |
| GR_VOTE_05 | Không ai bỏ phiếu | Không ai bị loại |
| GR_VOTE_06 | Đổi phiếu trước hết giờ | Phiếu cuối được tính |
| GR_VOTE_07 | Gửi trùng phiếu | Chỉ tính 1 |
| GR_VOTE_08 | Người chết / `LEFT` bỏ phiếu | Bị từ chối |
| GR_VOTE_09 | Bầu cho người chết / người ngoài phòng | Bị từ chối |
| GR_VOTE_10 | Bầu ngoài `DAY_VOTE` | Bị từ chối |
| GR_VOTE_11 | Mọi người sống đã bầu | `DAY_VOTE` kết thúc sớm |
| GR_VOTE_12 | 20 người bầu đồng thời (race) | Tổng phiếu = 20, không mất/không trùng |
| GR_VOTE_13 | Trong lúc bầu | Chỉ nhận `VOTE_PROGRESS` (số người đã bầu), không lộ ai bầu ai; `VOTE_RESULT` công khai đầy đủ |
| GR_VOTE_14 | `revealRoleOnDeath = false`, A bị loại | `VOTE_RESULT` không chứa vai A |

## 4. Điều kiện thắng (GR_WIN)

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_WIN_01 | Sói cuối cùng bị loại | Dân thắng sau `VOTE_RESULT`, không vào đêm |
| GR_WIN_02 | Sói giết khiến sói = người không phải sói (vd 2 vs 2) | Sói thắng sau `NIGHT_RESULT` |
| GR_WIN_03 | Loại nhầm dân khiến sói ≥ người không phải sói | Sói thắng sau `VOTE_RESULT` |
| GR_WIN_04 | Sói cuối cùng rời ván (`LEFT`) | Dân thắng ở lần kiểm kế tiếp (chốt với BE: kiểm ngay khi rời hay ở mốc kiểm kế tiếp) |
| GR_WIN_05 | Người không phải sói rời ván khiến sói ≥ số còn lại | Sói thắng (cùng mốc kiểm như GR_WIN_04) |
| GR_WIN_06 | Ván kết thúc (`ENDED`) | Không nhận thêm hành động; lộ toàn bộ vai **kể cả khi** `revealRoleOnDeath = false`; ghi `games` + `game_players` vào Postgres |
| GR_WIN_07 | 15 s sau `ENDED` | Phòng về `LOBBY`, giữ người chơi còn kết nối |
| GR_WIN_08 | Ván 8, 12, 20 người chơi hết bằng bot ngẫu nhiên 1.000 lần | Luôn kết thúc với đúng 1 phe thắng, không kẹt pha |

## 5. Mất kết nối, rời ván, kết nối lại (GR_DC)

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_DC_01 | Mất mạng 10 s ban ngày rồi vào lại | Gửi `sync` → `ROOM_SNAPSHOT` đúng phòng, vai, pha, thời gian còn lại; phiếu đã bỏ vẫn giữ |
| GR_DC_02 | Mất kết nối khi đến lượt hành động đêm | Vào lại còn giờ thì hành động được; hết giờ thì bỏ lượt |
| GR_DC_03 | Reload trang (F5) giữa ván | Như GR_DC_01; không bị coi là rời ván |
| GR_DC_04 | Mất kết nối lâu (qua nhiều pha) | Vẫn sống trong ván, không tự bị loại, chỉ bỏ lượt |
| GR_DC_05 | Người chơi bấm "Rời ván" giữa ván | Trạng thái `LEFT`, coi như chết; lộ vai theo `revealRoleOnDeath`; kiểm điều kiện thắng (GR_WIN_04/05) |
| GR_DC_06 | Người `LEFT` cố vào lại ván đang chạy | Chỉ được xem như người chết, không hồi sinh (chốt với BE) |
| GR_DC_07 | Host mất kết nối giữa ván | Ván vẫn chạy bằng timer; chỉ mất `SKIP_DISCUSSION` |
| GR_DC_08 | Tất cả mất kết nối | Ván không crash; dọn bởi TTL Redis theo GAME_RULES §6 |
| GR_DC_09 | Vào lại từ thiết bị/tab khác cùng tài khoản | Kết nối mới thay thế, kết nối cũ nhận thông báo và bị đóng |
| GR_DC_10 | Khách xoá dữ liệu trình duyệt rồi vào lại | Là người mới, không chiếm được chỗ của khách cũ |
| GR_DC_11 | Client thấy hổng `seq` | Tự `sync`, nhận state mới nhất, không lặp UI |
| GR_DC_12 | BE restart giữa ván (state ở Redis) | Ván tiếp tục sau khi client tự nối lại |
| GR_DC_13 | LiveKit rớt nhưng WebSocket game vẫn sống | Vẫn chơi được; UI báo mất âm thanh và tự nối lại |

## 6. Âm thanh theo pha (GR_AUDIO) — kiểm quyền LiveKit do server cấp

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_AUDIO_01 | `NIGHT`, dân sống | Không publish, không subscribe ai |
| GR_AUDIO_02 | `NIGHT`, sói sống | Publish + chỉ subscribe sói khác |
| GR_AUDIO_03 | `NIGHT`, người chết | Không publish, không nghe |
| GR_AUDIO_04 | Ban ngày, người chết | Không publish, nghe được |
| GR_AUDIO_05 | `LOBBY` / `ENDED` | Mọi người nói + nghe, kể cả người đã chết ở ván trước |
| GR_AUDIO_06 | Mỗi lần chuyển pha | Quyền được cập nhật trước hoặc cùng lúc `PHASE_CHANGED` (không có khoảng hở cho dân nghe sói) |

## 7. Bảo mật luật chơi (GR_SEC)

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_SEC_01 | Bắt toàn bộ payload WS của 1 dân trong cả ván | Không chứa vai người khác (trừ khi được lộ theo luật), mục tiêu sói, `SEER_RESULT`, lựa chọn Bác sĩ, phiếu trong lúc bầu |
| GR_SEC_02 | `ROOM_SNAPSHOT` sau `sync` | Cùng mức lọc như event thường |
| GR_SEC_03 | SUBSCRIBE `/topic/rooms/{code}` của phòng mình không thuộc | Bị từ chối |
| GR_SEC_04 | Gửi hành động với `playerId` của người khác | Server dùng danh tính từ token, bỏ qua `playerId` trong payload |
| GR_SEC_05 | Spam 100 hành động/giây | Bị giới hạn, không ảnh hưởng người khác |
| GR_SEC_06 | Tên hiển thị chứa HTML/script | Được escape ở mọi nơi hiển thị |

---

## Phụ lục: sau MVP (chưa cần test)

Giữ lại để dùng khi thêm vai mới qua `RoleBehavior`. Không chạy trong CI của MVP.

### Phù thủy (`WITCH`)
| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_POST_WITCH_01 | Phù thủy thấy ai bị sói chọn đêm nay (khi còn bình cứu) | Đúng người; không ai thì hiển thị "không ai" |
| GR_POST_WITCH_02 | Cứu người bị chọn | Người đó sống; hết bình cứu |
| GR_POST_WITCH_03 | Dùng bình cứu lần 2 trong ván | Bị từ chối |
| GR_POST_WITCH_04 | Đầu độc A | A chết; hết bình độc |
| GR_POST_WITCH_05 | Dùng 2 bình trong 1 đêm | Bình thứ 2 bị từ chối |
| GR_POST_WITCH_06 | Phù thủy bị chọn, tự cứu | Bị từ chối |
| GR_POST_WITCH_07 | Bác sĩ bảo vệ A, phù thủy độc A | A chết (bảo vệ không chặn độc) |
| GR_POST_WITCH_08 | Sói chọn A, độc B | A và B cùng chết, không phân biệt nguyên nhân |
| GR_POST_WITCH_09 | Độc sói cuối cùng trong đêm có sói giết khiến sói ≥ dân | Tính chết đồng thời rồi mới kiểm: hết sói → Dân thắng |

### Thợ săn (`HUNTER`)
| ID | Tình huống | Kỳ vọng |
|---|---|---|
| GR_POST_HUNTER_01 | Thợ săn bị sói giết | Được bắn 1 người sau `NIGHT_RESULT` |
| GR_POST_HUNTER_02 | Thợ săn bị loại | Được bắn ngay sau `VOTE_RESULT` |
| GR_POST_HUNTER_03 | Thợ săn bị độc | Được bắn (chốt khi thiết kế) |
| GR_POST_HUNTER_04 | Hết giờ không bắn / mất kết nối | Không ai chết thêm |
| GR_POST_HUNTER_05 | Bắn sói cuối cùng | Dân thắng ngay |
| GR_POST_HUNTER_06 | Bắn khiến sói ≥ số còn lại | Sói thắng ngay |
| GR_POST_HUNTER_07 | Bắn người đã chết | Bị từ chối |
| GR_POST_HUNTER_08 | Thợ săn rời ván (`LEFT`) | Không được bắn (chốt khi thiết kế) |
