# Tiêu chí nghiệm thu MVP

Mỗi AC có ID để gắn vào issue, PR và test. Tính năng xong khi mọi AC của nó có test tự động hoặc ghi rõ là kiểm thủ công. Chi tiết từng tình huống: `game-rules-test-cases.md`, `room-lobby-test-cases.md`.

## 1. Đăng nhập (AUTH)

| ID | Tiêu chí |
|---|---|
| AC-AUTH-01 | Đăng nhập Google → vào trang chủ, thấy tên + ảnh Google. Tạm dùng mock bật bằng cờ cấu hình; cờ **phải tắt** ở production. |
| AC-AUTH-02 | Google lỗi hoặc người dùng huỷ → về trang đăng nhập với thông báo dễ hiểu. |
| AC-AUTH-03 | Chơi khách với tên hiển thị 2–24 ký tự (sau trim); tên sai độ dài bị từ chối kèm thông báo. Khách dùng ảnh mặc định. |
| AC-AUTH-04 | Khách reload hoặc mở tab mới cùng trình duyệt vẫn là cùng một khách. |
| AC-AUTH-05 | Đăng xuất → token bị vô hiệu ở server; gọi API bằng token cũ trả 401. |
| AC-AUTH-06 | Token hết hạn được làm mới trong suốt khi đang chơi; không làm mới được thì báo người chơi và giữ chỗ khi đăng nhập lại. |
| AC-AUTH-07 | Mọi API phòng/game và kết nối WebSocket không có token hợp lệ đều bị từ chối (401 / đóng kết nối). |

## 2. Tạo phòng (ROOM)

| ID | Tiêu chí |
|---|---|
| AC-ROOM-01 | Tạo phòng với tên (bắt buộc) và mật khẩu (tuỳ chọn) → vào màn hình phân vai, là chủ phòng, thấy mã phòng và link mời. |
| AC-ROOM-02 | Mã phòng 6 ký tự Crockford Base32 (không có I, L, O, U), duy nhất trong số phòng đang hoạt động (ADR-0009). |
| AC-ROOM-03 | Danh sách người chơi cập nhật realtime (< 1 s). |
| AC-ROOM-04 | Phòng có tối đa `maxPlayers` người chơi (8–20, mặc định 12). Người vượt quá nhận "Phòng đã đầy" (`ROOM_FULL`). |
| AC-ROOM-05 | Chỉ chủ phòng thấy nút "Bắt đầu"; nút bị khoá khi < 8 người chơi hoặc tổng số thẻ vai ≠ số người chơi, có ghi chú lý do. |
| AC-ROOM-06 | Vào phòng khi ván đã bắt đầu (đúng mật khẩu nếu có) → thành khán giả: thấy toàn bộ, luôn tắt mic, không hành động, không chat kênh chung. |
| AC-ROOM-07 | Chủ phòng rời lobby → quyền chủ phòng chuyển cho người vào sớm nhất còn lại. Phòng `LOBBY` không hoạt động 2 giờ thì bị xoá. |
| AC-ROOM-08 | Mỗi người tối đa 1 phòng: vào phòng mới khi đang ở lobby khác thì tự rời phòng cũ; đang trong ván thì `409 GAME_IN_PROGRESS`. |
| AC-ROOM-09 | Cùng một tài khoản mở 2 tab cùng phòng không tạo 2 người chơi; tab mới thay thế kết nối của tab cũ. |
| AC-ROOM-10 | Phòng có mật khẩu: sai mật khẩu bị báo lỗi; sai 5 lần trong 30 s bị khoá 30 s; mật khẩu không bao giờ hiện trong link, API hay log. |
| AC-ROOM-11 | Host chọn số lượng từng vai (Sói, Dân ≥ 1; vai độc nhất và Sói nguyền tối đa 1) và thời gian từng pha trong màn hình phân vai. |
| AC-ROOM-12 | Có chat chữ: mọi người chat ở lobby; ban ngày chỉ người sống không bị câm; người chết và khán giả có kênh riêng. |

## 3. Mời người chơi (INVITE)

| ID | Tiêu chí |
|---|---|
| AC-INV-01 | "Sao chép link" sao chép `https://<domain>/r/<mã>` và báo "Đã sao chép". |
| AC-INV-02 | Mở link mời khi chưa đăng nhập → đăng nhập/khách → tự vào đúng phòng đó. |
| AC-INV-03 | Nút "Sao chép mã phòng" sao chép đúng 6 ký tự mã. |
| AC-INV-05 | Link tới phòng đã đóng/không tồn tại → trang "Phòng không tồn tại hoặc đã kết thúc" có nút về trang chủ. |

_Sau MVP: mời qua email._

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

| ID | Tiêu chí |
|---|---|
| AC-GAME-01 | Bắt đầu (≥ 8 người chơi) → mỗi người chỉ thấy vai của mình; phe Sói thấy đồng bọn ở `ROLE_REVEAL`. |
| AC-GAME-01d | Người bị Pháp sư câm: cả phòng thấy biểu tượng câm; suốt buổi sáng đó họ không nói, chat, bầu hay dùng khả năng nào; vẫn nghe, xem, rời phòng được. |
| AC-GAME-01c | Chia vai: **tự lật thẻ** (mặc định, 30 s, ai bấm trước được trước, hết giờ hệ thống chia phần còn lại) hoặc **tự động**. |
| AC-GAME-01b | Host chọn quản trò: tự động (mặc định), một người, hoặc bốc thăm. Quản trò là người không nhận vai, thấy toàn bộ ván, kết thúc sớm được pha. Mọi người luôn nhận lời dẫn bằng chữ. |
| AC-GAME-02 | Ván chạy đúng state machine (GAME_RULES §3), từ `ROLE_PICK`/`ROLE_REVEAL` tới `ENDED`, gồm `NIGHT_WITCH`, `HUNTER_SHOT` khi có. |
| AC-GAME-03 | Mỗi phase có đồng hồ đếm ngược đồng bộ giữa mọi người (lệch ≤ 1 s); hết giờ server tự chuyển phase. |
| AC-GAME-04 | Ban đêm: người không phải Sói bị tắt mic và không nghe gì; Sói chỉ nói/nghe với nhau. Thực thi bằng quyền LiveKit do server cấp. |
| AC-GAME-05 | Người chết: luôn tắt mic, không bầu, không dùng kỹ năng; ban ngày nghe được, ban đêm không. Vai lộ khi chết nếu `revealRoleOnDeath` (mặc định bật). |
| AC-GAME-06 | Kết thúc ván: mọi người thấy phe thắng và vai của tất cả; sau 15 s phòng về lobby. |
| AC-GAME-06b | Rời ván giữa chừng = chết (`LEFT`); mất kết nối thì vẫn ở trong ván và chỉ bỏ lượt. |
| AC-GAME-07 | Mọi hành động không hợp lệ (sai pha, sai vai, đã chết, bị câm, mục tiêu sai) bị từ chối, state không đổi. |
| AC-GAME-08 | Người chơi không bao giờ nhận vai/hành động đêm của người khác trước khi lộ theo luật (chỉ quản trò là người và khán giả nhận dữ liệu đầy đủ). |

## 6. Thoại (RTC) — chỉ voice + ảnh đại diện, không video ở MVP

| ID | Tiêu chí |
|---|---|
| AC-RTC-01 | Vào phòng → được hỏi quyền mic (không hỏi camera); từ chối vẫn chơi được (không tiếng). |
| AC-RTC-02 | Bật/tắt mic của chính mình hoạt động ở lobby và ban ngày (khi còn sống); mỗi người hiển thị bằng ảnh đại diện. |
| AC-RTC-03 | Có chỉ báo ai đang nói. |
| AC-RTC-04 | Token LiveKit chỉ cấp cho người trong phòng, hết hạn ngắn, quyền publish theo trạng thái (sống/chết, ngày/đêm, bị câm). |
| AC-RTC-05 | Hoạt động qua mạng có NAT chặt (TURN) — kiểm thủ công trên 4G trước release. |

## 7. Phi chức năng (NFR)

| ID | Tiêu chí |
|---|---|
| AC-NFR-01 | Phòng 20 người: p95 độ trễ broadcast event < 200 ms (load test L1). |
| AC-NFR-02 | 50 phòng × 20 người đồng thời trên cấu hình staging không lỗi (L2). |
| AC-NFR-03 | Trang chủ tải xong (LCP) < 2,5 s trên 4G giả lập. |
| AC-NFR-04 | Chạy trên Chrome, Edge, Firefox, Safari bản mới nhất và Safari iOS / Chrome Android. |
| AC-NFR-05 | Không có lỗ hổng mức High/Critical trong quét phụ thuộc (Dependabot / OWASP dependency-check / npm audit). |
