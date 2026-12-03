# Tiêu chí nghiệm thu MVP

Định dạng Given / When / Then. Mỗi AC có ID để gắn vào issue, PR và test (vd `@DisplayName("AC-ROOM-02 ...")`).
Một tính năng được coi là xong khi **mọi AC** của nó có test tự động (unit/integration/E2E) hoặc được ghi rõ là kiểm thủ công.

## 1. Đăng nhập (AUTH)

| ID | Tiêu chí |
|---|---|
| AC-AUTH-01 | Given chưa đăng nhập, When bấm "Đăng nhập Google" và đồng ý, Then vào trang chủ, thấy tên + avatar Google. (Tạm thời dùng mock bật bằng cờ cấu hình; cờ này **phải tắt** ở production.) |
| AC-AUTH-02 | Given Google trả lỗi hoặc người dùng hủy, Then quay lại trang đăng nhập với thông báo dễ hiểu, không lỗi trắng trang. |
| AC-AUTH-03 | When chọn "Chơi với tư cách khách" và nhập tên hiển thị (2–20 ký tự, không chỉ khoảng trắng), Then vào trang chủ với tên đó. Tên rỗng/quá dài bị từ chối với thông báo. |
| AC-AUTH-04 | Given là khách, When reload trang hoặc mở tab mới cùng trình duyệt, Then vẫn là cùng một khách (không tạo danh tính mới). |
| AC-AUTH-05 | Given đã đăng nhập, When đăng xuất, Then token bị vô hiệu ở server; gọi API bằng token cũ trả 401. |
| AC-AUTH-06 | Token hết hạn được làm mới trong suốt khi đang chơi; nếu không làm mới được, người chơi được báo và giữ được chỗ trong phòng khi đăng nhập lại (xem GR_DC). |
| AC-AUTH-07 | Mọi API phòng/game và kết nối WebSocket không có token hợp lệ đều bị từ chối (401 / đóng kết nối). |

## 2. Tạo phòng (ROOM)

| ID | Tiêu chí |
|---|---|
| AC-ROOM-01 | Given đã đăng nhập, When tạo phòng với **tên (bắt buộc)** và **mật khẩu (tuỳ chọn)**, Then vào màn hình phân vai của phòng mới, là chủ phòng, thấy mã phòng và link mời. |
| AC-ROOM-02 | Mã phòng 6 ký tự Crockford Base32 (không có I, L, O, U), duy nhất trong số phòng đang hoạt động (ADR-0009). |
| AC-ROOM-03 | Lobby hiển thị danh sách người chơi realtime: ai vào/ra thì mọi người thấy trong < 1 s. |
| AC-ROOM-04 | Phòng có tối đa `maxPlayers` người chơi (8–20, mặc định 12). Người vượt quá nhận "Phòng đã đầy" (`ROOM_FULL`). |
| AC-ROOM-05 | Chỉ chủ phòng thấy nút "Bắt đầu"; nút bị khoá khi < 8 người chơi hoặc tổng số thẻ vai ≠ số người chơi, có ghi chú lý do. |
| AC-ROOM-06 | Khi ván đã bắt đầu, người mới vào (đúng mật khẩu nếu có) thành **khán giả**: thấy đầy đủ thông tin người chơi, luôn tắt mic, không hành động, không chat vào kênh chung. |
| AC-ROOM-07 | Chủ phòng rời lobby → quyền chủ phòng chuyển cho người vào sớm nhất còn lại. Phòng `LOBBY` không hoạt động 2 giờ thì bị xoá (GAME_RULES §6). |
| AC-ROOM-08 | Một người không thể ở hai phòng cùng lúc; vào phòng mới thì tự rời phòng cũ (ở lobby) hoặc bị hỏi xác nhận (khi đang chơi). |
| AC-ROOM-10 | Phòng có mật khẩu: sai mật khẩu bị báo lỗi; sai 5 lần trong 30 s bị khoá 30 s; mật khẩu không bao giờ hiện trong link, API hay log. |
| AC-ROOM-11 | Host chọn số lượng từng vai (Sói, Dân ≥ 1; vai độc nhất và Sói nguyền tối đa 1) và thời gian từng pha trong màn hình phân vai. |
| AC-ROOM-12 | Có chat chữ: mọi người chat ở lobby; ban ngày chỉ người sống không bị câm; người chết và khán giả có kênh riêng. |
| AC-ROOM-09 | Cùng một tài khoản mở 2 tab cùng phòng không tạo 2 người chơi; tab mới thay thế kết nối của tab cũ. |

## 3. Mời người chơi (INVITE)

| ID | Tiêu chí |
|---|---|
| AC-INV-01 | Nút "Sao chép link" sao chép link dạng `https://<domain>/r/<roomId>` vào clipboard và báo "Đã sao chép". |
| AC-INV-02 | Mở link mời khi chưa đăng nhập → qua bước đăng nhập/khách → tự vào đúng phòng đó (không về trang chủ). |
| AC-INV-03 | Nút "Sao chép mã phòng" sao chép đúng 6 ký tự mã. |
| AC-INV-05 | Link mời tới phòng đã đóng/không tồn tại → trang "Phòng không tồn tại hoặc đã kết thúc" với nút về trang chủ. |

_Sau MVP: mời qua email (nhập nhiều địa chỉ, kiểm định dạng, giới hạn tần suất, escape tên trong nội dung thư)._

## 4. Ô tìm kiếm phòng (SEARCH)

Một ô nhập duy nhất chấp nhận **mã phòng** hoặc **link phòng**.

| ID | Input | Kết quả mong đợi |
|---|---|---|
| AC-SEARCH-01 | `ABC123` (mã hợp lệ, phòng tồn tại) | Vào phòng |
| AC-SEARCH-02 | `abc123`, `  ABC123  `, `ABC-123`, `AB C123` | Chuẩn hoá: upper-case, bỏ khoảng trắng và `-` → vào phòng |
| AC-SEARCH-02b | Mã có `O`, `I`, `L` (vd `4O1LK2`) | Đổi `O→0`, `I/L→1` rồi tra (ADR-0009) |
| AC-SEARCH-03 | `https://<domain>/r/ABC123` | Vào phòng |
| AC-SEARCH-04 | `<domain>/r/ABC123` (thiếu https), có `?utm=...` hoặc `#...`, có `/` cuối | Vào phòng |
| AC-SEARCH-04b | `https://<domain>/?room=ABC123` | Vào phòng (lookup nhận query `room`) |
| AC-SEARCH-05 | `https://evil.com/r/ABC123` | Từ chối: "Link không thuộc ứng dụng" (không chuyển hướng ra ngoài) |
| AC-SEARCH-06 | Mã đúng định dạng nhưng không tồn tại | "Không tìm thấy phòng" |
| AC-SEARCH-07 | Rỗng, chỉ khoảng trắng, chuỗi rác, chuỗi rất dài (> 2.000 ký tự), `<script>` | Thông báo "Mã hoặc link không hợp lệ", không gọi API thừa, không lỗi |
| AC-SEARCH-08 | Nhấn Enter và bấm nút "Vào" đều có cùng hành vi | — |

## 5. Vòng chơi cơ bản (GAME)

Luật chi tiết: `GAME_RULES.md`; test case: `game-rules-test-cases.md`.

| ID | Tiêu chí |
|---|---|
| AC-GAME-01 | Khi chủ phòng bắt đầu (≥ 8 người), mỗi người thấy **chỉ vai của mình** (sói thấy thêm đồng đội sói). Bộ vai theo GAME_RULES §1–§2 (Dân, Sói, Sói nguyền, Tiên tri, Bảo vệ, Phù thủy, Thợ săn, Pháp sư câm lặng). |
| AC-GAME-01d | Người bị Pháp sư câm lặng: cả phòng thấy biểu tượng câm cạnh tên họ suốt ban ngày; họ không nói được (mic bị server tắt) không chat, **không bỏ phiếu**, không dùng khả năng nào (kể cả Thợ săn bắn, host bỏ qua thảo luận); vẫn nghe, xem và rời phòng được. |
| AC-GAME-01c | Host chọn cách chia vai ở lobby: **Tự lật thẻ** (mặc định) hoặc **Tự động**. Tự lật thẻ: trong 30 s mọi người thấy hàng thẻ úp, mỗi người lấy 1 thẻ và chỉ mình thấy vai; người khác thấy thẻ đã có người lấy. Ai bấm trước được trước. Hết giờ, hệ thống chia thẻ còn lại. |
| AC-GAME-01b | Trước khi bắt đầu, host chọn quản trò: Tự động (mặc định), một người trong phòng, hoặc bốc thăm. Quản trò là người không nhận vai, thấy toàn bộ ván và có thể kết thúc sớm pha. Mọi người luôn nhận lời dẫn bằng chữ. |
| AC-GAME-02 | Ván chạy theo state machine ở GAME_RULES §3: `ROLE_REVEAL → NIGHT → NIGHT_WITCH → DAY_ANNOUNCE → DAY_DISCUSSION → DAY_VOTE → VOTE_RESULT → NIGHT…` (+ `HUNTER_SHOT` khi Thợ săn chết) cho tới `ENDED`. Host (chế độ Tự động) hoặc quản trò có thể kết thúc thảo luận sớm. |
| AC-GAME-03 | Mỗi phase có đồng hồ đếm ngược đồng bộ giữa mọi người (lệch ≤ 1 s); hết giờ server tự chuyển phase. |
| AC-GAME-04 | Ban đêm: mic của người không phải sói bị tắt và họ không nghe gì; sói chỉ nói/nghe với nhau. Thực thi bằng quyền LiveKit do server cấp, không chỉ ẩn trên UI (GAME_RULES §5). |
| AC-GAME-05 | Người chết: luôn bị tắt mic, không bỏ phiếu, không dùng kỹ năng; ban ngày nghe/xem được, ban đêm không nghe gì. Vai lộ khi chết nếu `revealRoleOnDeath` bật (mặc định bật, host tắt được ở lobby). |
| AC-GAME-06 | Kết thúc ván: mọi người thấy phe thắng và vai của tất cả người chơi (bất kể `revealRoleOnDeath`); sau 15 s phòng về lobby để chơi lại. |
| AC-GAME-06b | Rời ván giữa chừng = chết (`LEFT`); mất kết nối thì vẫn ở trong ván và chỉ bỏ lượt. |
| AC-GAME-07 | Mọi hành động không hợp lệ gửi lên server (sai phase, sai vai, người chết, mục tiêu không hợp lệ) bị từ chối, state không đổi. |
| AC-GAME-08 | Server không bao giờ gửi vai/hành động đêm của người khác xuống client trước khi ván kết thúc (kiểm bằng cách bắt payload WebSocket). |

## 6. Thoại (RTC) — chỉ voice + ảnh đại diện, không video ở MVP

| ID | Tiêu chí |
|---|---|
| AC-RTC-01 | Vào phòng → được hỏi quyền mic (không hỏi camera); từ chối vẫn chơi được (không tiếng). |
| AC-RTC-02 | Bật/tắt mic của chính mình hoạt động ở lobby và ban ngày (khi còn sống); mỗi người hiển thị bằng ảnh đại diện. |
| AC-RTC-03 | Có chỉ báo ai đang nói. |
| AC-RTC-04 | Token LiveKit chỉ cấp cho người trong phòng, hết hạn hợp lý, quyền publish đúng theo trạng thái (sống/chết, ngày/đêm). |
| AC-RTC-05 | Hoạt động qua mạng có NAT chặt (TURN) — kiểm thủ công trên 4G trước release. |

## 7. Phi chức năng (NFR)

| ID | Tiêu chí |
|---|---|
| AC-NFR-01 | Phòng 20 người: p95 độ trễ broadcast event < 200 ms (load test L1). |
| AC-NFR-02 | 50 phòng × 20 người đồng thời trên cấu hình staging không lỗi (L2). |
| AC-NFR-03 | Trang chủ tải xong (LCP) < 2,5 s trên 4G giả lập. |
| AC-NFR-04 | Chạy trên Chrome, Edge, Firefox, Safari bản mới nhất và Safari iOS / Chrome Android. |
| AC-NFR-05 | Không có lỗ hổng mức High/Critical trong quét phụ thuộc (Dependabot / OWASP dependency-check / npm audit). |
