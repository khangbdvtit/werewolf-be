# Test case phòng, lobby, chat, khán giả, giao diện

Nguồn: `GAME_RULES.md` (§0–§2, §4), `api/REST.md`, `api/WEBSOCKET.md`. ❔ = chưa có trong tài liệu.

## 1. Tạo phòng, tên, mật khẩu (RM)

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| RM_01 | Tạo phòng với tên hợp lệ, không mật khẩu | `201`; phòng mở, `hasPassword = false`; người tạo là host |
| RM_02 | Tên rỗng / chỉ khoảng trắng / > 40 ký tự sau trim | `400 VALIDATION_FAILED` |
| RM_03 | Tên chứa HTML/script | Lưu nguyên văn, hiển thị đã escape ở mọi nơi |
| RM_04 | Mật khẩu 4–32 ký tự | `201`; `hasPassword = true` |
| RM_05 | Mật khẩu 3 ký tự / 33 ký tự | `400 VALIDATION_FAILED` |
| RM_06 | Mọi response REST/WS liên quan phòng (`RoomDetail`, `RoomSummary`, `ROOM_SNAPSHOT`, `SETTINGS_UPDATED`) | Không chứa mật khẩu hay hash dưới bất kỳ tên trường nào |
| RM_07 | Kiểm DB | Cột mật khẩu là hash BCrypt (`$2a$`/`$2b$`), không phải chuỗi gốc; 2 phòng cùng mật khẩu có hash khác nhau |
| RM_08 | Log server khi tạo/vào phòng có mật khẩu | Không có mật khẩu trong log (kể cả log request body) |
| RM_09 | Vào phòng có mật khẩu, đúng mật khẩu | `200 RoomDetail`, phát `PLAYER_JOINED` |
| RM_10 | Thiếu / sai mật khẩu | `403 WRONG_PASSWORD` |
| RM_11 | Sai 5 lần trong 30 s | Lần tiếp theo `429 RATE_LIMITED` trong 30 s, **kể cả khi nhập đúng**; sau 30 s vào được |
| RM_12 | Giới hạn sai mật khẩu tính theo user + phòng | User khác vào cùng phòng không bị khoá; cùng user vào phòng khác không bị khoá |
| RM_13 | Đã là thành viên gọi `join` lại (idempotent) | Không cần mật khẩu |
| RM_14 | Link mời / mã phòng của phòng có mật khẩu | Link không chứa mật khẩu; mở link → FE hỏi mật khẩu trước khi gọi `join` (dựa vào `hasPassword`) |
| RM_15 | Vào bằng ô tìm kiếm (mã hoặc link) phòng có mật khẩu | Như RM_14 |
| RM_16 | Khán giả vào phòng có mật khẩu khi đang chơi | Vẫn phải nhập đúng mật khẩu |
| RM_17 | Phòng đầy (`maxPlayers`) | `409 ROOM_FULL` |
| RM_18 | Host giảm `maxPlayers` < số thành viên hiện tại | `400 VALIDATION_FAILED` |
| RM_19 | Ảnh đại diện: user Google có ảnh / user Google không có ảnh / khách | Ảnh Google / ảnh mặc định / ảnh mặc định (`APP_DEFAULT_AVATAR_URL`, FE phục vụ được, không 404) |

## 2. Số lượng vai do host chọn (RC) — `settings.roleCounts`

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| RC_00 | Phòng mới tạo: `roleDealing` | Mặc định `PICK` |
| RC_01 | Phòng mới tạo | Mặc định 2 Sói, 1 Tiên tri, 1 Bảo vệ, 1 Phù thủy, 3 Dân (8 thẻ) |
| RC_02 | Sói = 0 hoặc Dân = 0 | `400 VALIDATION_FAILED` (tối thiểu 1) |
| RC_03 | Sói = 10, Dân = 10 (không có tối đa riêng) | Hợp lệ nếu đúng ràng buộc tổng và phe Sói |
| RC_04 | Tiên tri / Bảo vệ / Phù thủy / Thợ săn / Pháp sư câm lặng = 2 | `400 VALIDATION_FAILED` (tối đa 1) |
| RC_05 | Sói nguyền = 2 | `400` (tối đa 1); Sói nguyền tính **riêng** khỏi số Sói (Sói = 1 + Sói nguyền = 1 hợp lệ) |
| RC_06 | Số âm, số thập phân, chuỗi, vai không tồn tại (`DETECTIVE`, `KNIGHT`) | `400 VALIDATION_FAILED` |
| RC_07 | Gửi thiếu vai trong object | Vai thiếu = 0 (REST.md) |
| RC_08 | Tổng số thẻ > `maxPlayers` | `400 VALIDATION_FAILED` |
| RC_09 | Ràng buộc phe Sói | Phe Sói (Sói + Sói nguyền) ít hơn số người chơi; **không** còn luật "dưới một nửa". Vd 8 thẻ: 6 Sói + 1 Sói nguyền + 1 Dân hợp lệ; 7 Sói + 1 Sói nguyền (0 Dân) bị từ chối vì Dân ≥ 1 |
| RC_10 | Phe Sói ≥ phần còn lại ngay từ đầu (vd 5 Sói + 3 Dân) | Bắt đầu được; Sói thắng ở cuối pha đầu tiên có kiểm thắng, không crash, không kẹt pha |
| RC_11 | Bấm bắt đầu khi tổng thẻ ≠ số người chơi (không tính quản trò là người và khán giả) | `409 ROLE_COUNT_MISMATCH`; FE hiển thị chênh lệch và gợi ý sửa |
| RC_12 | Có quản trò là người | Tổng thẻ phải = số thành viên − 1 |
| RC_13 | Bắt đầu với < 8 người chơi | `409 NOT_ENOUGH_PLAYERS` |
| RC_14 | Người không phải host sửa `roleCounts` / sửa khi đang chơi | `NOT_HOST` / `409 GAME_IN_PROGRESS` |
| RC_15 | Host sửa `roleCounts` | Mọi người trong lobby nhận `SETTINGS_UPDATED` |
| RC_16 | `GAME_STARTED.roleCounts` | Khớp cài đặt (công khai số lượng từng vai, không lộ ai giữ vai nào) |
| RC_17 | Phân thẻ 10.000 lần với cùng `roleCounts` | Mỗi ghế có xác suất giữ mỗi vai đều trong ±2% |

## 3. Thời gian pha (TM)

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| TM_01 | Phòng mới | `nightSeconds = 45`, `discussionSeconds = 180`, `voteSeconds = 60` |
| TM_02 | Biên hợp lệ: đêm 30/180, thảo luận 30/600, bầu 15/120 | Lưu được |
| TM_03 | Ngoài biên (29, 181, 601, 14, 121, âm, không phải số) | `400 VALIDATION_FAILED` |
| TM_04 | Host chỉnh rồi bắt đầu | `endsAt` của mỗi pha đúng giá trị mới (sai số ≤ 1 s) |
| TM_05 | Người không phải host chỉnh / chỉnh khi đang chơi | `NOT_HOST` / `GAME_IN_PROGRESS` |
| TM_06 | Đồng hồ trên client lệch giờ máy 5 phút | Đếm ngược vẫn đúng (dựa trên `endsAt` + độ lệch server, không dùng giờ máy thô) |

## 4. Chat chữ (CH) — GAME_RULES §4.1

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| CH_01 | `LOBBY` / `ENDED`: mọi thành viên chat | `CHAT_MESSAGE` tới cả phòng |
| CH_02 | Ban ngày: người sống không bị câm, quản trò là người | Gửi được |
| CH_03 | Ban ngày: người bị câm gửi chat | Xem GR_ROLE_SIL_07 |
| CH_04 | Ban đêm / `ROLE_PICK` / `ROLE_REVEAL` / `NIGHT_WITCH` / `HUNTER_SHOT`: bất kỳ ai gửi kênh `ROOM` | `CHAT_NOT_ALLOWED` |
| CH_05 | Người chết / khán giả gửi kênh `ROOM` trong ván | `CHAT_NOT_ALLOWED`; họ vẫn đọc được chat chung |
| CH_06 | Kênh `SPECTATOR` | Chỉ người chết, khán giả, quản trò là người gửi/đọc được; người sống gửi → `CHAT_NOT_ALLOWED`, và **không bao giờ** nhận `SPECTATOR_CHAT` (kiểm payload) |
| CH_07 | Tin > 200 ký tự / rỗng / chỉ khoảng trắng | Bị từ chối |
| CH_08 | Tin chứa HTML/script | Hiển thị đã escape |
| CH_09 | Spam 20 tin/giây | Bị giới hạn tần suất (❔ cần làm rõ ngưỡng) |
| CH_10 | Vào phòng sau | Không thấy tin cũ (không lưu lịch sử) |
| CH_11 | `WOLF_CHAT` ban đêm | Chỉ Sói còn sống, quản trò là người, khán giả nhận; người sống khác không nhận; không lẫn vào `CHAT_MESSAGE` |

## 5. Khán giả (SP) — GAME_RULES §4.2 + Kam 03/12

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| SP_01 | Người chưa ở trong ván vào phòng `IN_GAME` | Thành khán giả (`me.isSpectator = true`), không có vai, không lấy thẻ |
| SP_02 | Người `LEFT` vào lại | Thành khán giả |
| SP_03 | Khán giả thứ 21 | `409 ROOM_FULL`; khán giả không tính vào `maxPlayers` |
| SP_04 | Khán giả thấy toàn bộ | Nhận `SPECTATOR_VIEW` (`FullView`: vai, lựa chọn đêm, `silencedId`, `bittenId`, `curseIntent`; riêng khán giả/quản trò mới thấy `silencedId`, `NIGHT_RESULT` không còn trường này) khi vào xem, đầu ván và mỗi khi có thay đổi |
| SP_05 | Chống lộ thông tin từ khán giả sang người sống | Khán giả luôn tắt mic; không gửi được kênh `ROOM` trong ván; kênh `SPECTATOR` không tới người sống; mọi event riêng của khán giả gửi qua `/user/queue/events` (không qua topic chung mà người sống cũng subscribe) |
| SP_06 | Người sống bắt toàn bộ payload (topic chung + kênh riêng) khi có khán giả | Không bao giờ nhận `SPECTATOR_VIEW` hay `SPECTATOR_CHAT`; topic chung không chứa vai ẩn |
| SP_07 | Người chết | Ở kênh `SPECTATOR` nhưng **không** nhận `SPECTATOR_VIEW` (chỉ thông tin công khai). Rủi ro đã chấp nhận: khán giả có thể kể vai trong kênh `SPECTATOR` cho người chết đọc; người chết không nói/chat được với người sống nên không lộ ra ngoài |
| SP_08 | Khán giả nghe | Ban ngày nghe, ban đêm không nghe; luôn tắt mic |
| SP_09 | Khán giả gửi hành động (`NIGHT_TARGET`, `VOTE`, `PICK_CARD`, `SKIP_DISCUSSION`) hoặc chat kênh `ROOM` trong ván | `ACTION_NOT_ALLOWED` / `CHAT_NOT_ALLOWED` |
| SP_10 | Hết ván, `RETURNED_TO_LOBBY` | Khán giả thành thành viên theo thứ tự vào nếu còn chỗ; còn lại vẫn là khán giả |
| SP_11 | Khán giả mất kết nối rồi vào lại | Vẫn là khán giả, nhận lại snapshot đúng |
| SP_12 | Khán giả không tính vào kiểm thắng, đếm phiếu, điều kiện kết thúc pha sớm | Đúng |

## 6. Lời dẫn quản trò tự động (NR)

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| NR_01 | Mỗi chuyển pha | Mọi người (kể cả khán giả, người chết) nhận `NARRATOR_MESSAGE { id, text, key, params }` |
| NR_02 | `text` tiếng Việt đúng với `key` + `params` (vd `NIGHT_FALLS`, `{day: 2}` → "Đêm thứ 2...") | Đúng cho mọi `key` |
| NR_03 | UI | Dòng lời dẫn nằm **dưới lưới thẻ** ở màn hình chính, hiện từng ký tự (hiệu ứng gõ) |
| NR_04 | Tin mới tới khi tin cũ chưa gõ xong | Tin cũ hiện hết ngay, rồi gõ tin mới; không mất tin, không trộn chữ |
| NR_05 | 5 tin tới liên tiếp trong 1 s | Hiển thị lần lượt, cuối cùng đúng tin mới nhất |
| NR_06 | `text` chứa tên người chơi có HTML | Đã escape |
| NR_07 | `prefers-reduced-motion` bật | Hiện cả câu ngay, không gõ từng chữ (khả năng tiếp cận) |
| NR_08 | Trình đọc màn hình | Dòng lời dẫn có `aria-live="polite"`, đọc cả câu một lần (không đọc từng ký tự) |

## 7. Luồng màn hình và lưới thẻ (UI) — kiểm bằng Playwright

Luồng (Kam 03/12): Tạo phòng (tên + mật khẩu) → **màn hình phân vai** (host chọn số lượng vai, chờ người chơi ngay tại đây) → bấm **"Bắt đầu"** → **màn hình trò chơi** với lưới thẻ để lật.

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| UI_01 | Tạo phòng xong | Chuyển thẳng sang màn hình phân vai, không qua trang khác |
| UI_02 | Màn hình phân vai: người khác vào | Danh sách người chơi cập nhật realtime ngay trên màn hình này |
| UI_03 | Người không phải host ở màn hình phân vai | Thấy số lượng vai (chỉ đọc), không có nút "Bắt đầu" |
| UI_04 | Host chỉnh số lượng vai sai ràng buộc | Báo lỗi ngay tại ô đó (RC_02–RC_09), nút "Bắt đầu" khoá khi tổng thẻ ≠ số người hoặc < 8 người, kèm lý do |
| UI_05 | Bấm "Bắt đầu" hợp lệ | Mọi người chuyển sang màn hình trò chơi |
| UI_06 | Màn hình trò chơi | Lưới thẻ úp; với `PICK` (mặc định) người chơi lật thẻ trên lưới này; lời dẫn nằm dưới lưới (NR_03) |
| UI_07 | Viewport **320 px** | Lưới **1 cột**, không cuộn ngang, chữ và nút không bị cắt |
| UI_08 | Viewport tăng dần | Lưới 1 → 2 → 3 → 4 cột; **không bao giờ quá 4 cột** kể cả 1920 px+. ❔ cần FE chốt điểm ngắt (đề xuất kiểm tại 320, 480, 768, 1024, 1440, 1920) |
| UI_09 | Lưới màn hình phân vai và lưới lật thẻ | Cùng quy tắc cột |
| UI_10 | 20 thẻ ở 320 px | Cuộn dọc được, không tràn ngang |
| UI_11 | Xoay ngang điện thoại | Số cột cập nhật theo chiều rộng mới, không mất trạng thái |
| UI_12 | Thẻ dùng được bằng bàn phím (Tab, Enter/Space để lật) và có nhãn cho trình đọc màn hình (không đọc tên vai của thẻ úp) | Đúng |
| UI_13 | Ảnh đại diện lỗi tải | Hiện ảnh mặc định |

## 8. Quản lý phòng, chơi lại, vào lại, emoji (Kam 05/12)

| ID | Tình huống | Kỳ vọng |
|---|---|---|
| RM_01 | Hết ván, chủ phòng bấm "Chơi lại" | Cả phòng về màn hình phân vai ngay, giữ cài đặt và số vai; không bấm thì 15 giây sau cũng tự về |
| RM_02 | Người không phải chủ phòng (và không phải quản trò) ở màn hết ván | Không có nút "Chơi lại", thấy "Chờ chủ phòng…" |
| RM_03 | Chủ phòng mời một người ra ở LOBBY | Người đó về trang chủ với thông báo; vào lại bằng link → `403 KICKED` |
| RM_04 | Mời ra khi đang chơi / người không phải chủ phòng gọi kick | `409 GAME_IN_PROGRESS` / `403 FORBIDDEN` |
| RM_05 | Chủ phòng khoá phòng | Người ngoài vào → `403 ROOM_LOCKED`; thành viên F5 vẫn vào lại được; mở khoá thì vào bình thường |
| RM_06 | Đổi quản trò giữa ván sang một khán giả | Khán giả đó thành quản trò (nói mọi kênh, bấm được kết thúc pha); quản trò cũ thành khán giả |
| RM_07 | Đổi quản trò sang một người chơi đang có vai | `400 VALIDATION_FAILED` |
| RC_R1 | Mất mạng 30 giây giữa ván rồi có lại | Tự nối lại, giữ vai và chỗ, thấy đúng pha hiện tại |
| RC_R2 | Mất kết nối quá 60 giây giữa ván | Bị coi là rời phòng (`PLAYER_DIED` `cause: LEFT`), vai vẫn giấu |
| RC_R3 | Đang mất kết nối | FE báo "Mất kết nối, đang nối lại…" và không cho gửi |
| EM_01 | Thả emoji lúc thảo luận | Cả phòng thấy emoji trên avatar người thả trong vài giây |
| EM_02 | Thả emoji ban đêm, khi đã chết, khi bị câm, khi là khán giả | Bị từ chối `CHAT_NOT_ALLOWED`, không ai thấy |
| EM_03 | Bấm emoji liên tục | Tối đa khoảng 1 emoji mỗi 0,7 giây, không báo lỗi |
| BOT_01 | Chủ phòng thêm 7 bot vào phòng 1 người | Đủ 8 người, mỗi bot có nhãn "Bot", bắt đầu được |
| BOT_02 | Thêm bot khi phòng đầy / khi đang chơi / không phải chủ phòng | `409 ROOM_FULL` / `409 GAME_IN_PROGRESS` / `403 FORBIDDEN` |
| BOT_03 | Ván có bot | Bot lấy thẻ, hành động ban đêm và bỏ phiếu trong vài giây đầu mỗi pha; không có lệnh nào bị từ chối; ván đi tới hết |
| BOT_04 | Bot là Sói / Tiên tri | Không cắn hay treo đồng bọn / không soi lại người đã soi |
| BOT_05 | Chủ phòng mời bot ra; người thật cuối cùng rời phòng chỉ còn bot | Bot biến khỏi danh sách; phòng đóng |
| RULE_01 | Bấm "Luật chơi" ở sảnh hoặc trong ván | Mở hộp tóm tắt luật và các vai, đóng bằng Esc hoặc nút Đóng |
