# Tiêu chí nghiệm thu MVP

Định dạng Given / When / Then. Mỗi AC có ID để gắn vào issue, PR và test (vd `@DisplayName("AC-ROOM-02 ...")`).
Một tính năng được coi là xong khi **mọi AC** của nó có test tự động (unit/integration/E2E) hoặc được ghi rõ là kiểm thủ công.

## 1. Đăng nhập (AUTH)

| ID | Tiêu chí |
|---|---|
| AC-AUTH-01 | Given chưa đăng nhập, When bấm "Đăng nhập Google" và đồng ý, Then vào trang chủ, thấy tên + avatar Google. |
| AC-AUTH-02 | Given Google trả lỗi hoặc người dùng hủy, Then quay lại trang đăng nhập với thông báo dễ hiểu, không lỗi trắng trang. |
| AC-AUTH-03 | When chọn "Chơi với tư cách khách" và nhập tên hiển thị (2–20 ký tự, không chỉ khoảng trắng), Then vào trang chủ với tên đó. Tên rỗng/quá dài bị từ chối với thông báo. |
| AC-AUTH-04 | Given là khách, When reload trang hoặc mở tab mới cùng trình duyệt, Then vẫn là cùng một khách (không tạo danh tính mới). |
| AC-AUTH-05 | Given đã đăng nhập, When đăng xuất, Then token bị vô hiệu ở server; gọi API bằng token cũ trả 401. |
| AC-AUTH-06 | Token hết hạn được làm mới trong suốt khi đang chơi; nếu không làm mới được, người chơi được báo và giữ được chỗ trong phòng khi đăng nhập lại (xem GR_DC). |
| AC-AUTH-07 | Mọi API phòng/game và kết nối WebSocket không có token hợp lệ đều bị từ chối (401 / đóng kết nối). |

## 2. Tạo phòng (ROOM)

| ID | Tiêu chí |
|---|---|
| AC-ROOM-01 | Given đã đăng nhập (Google hoặc khách), When bấm "Tạo phòng", Then vào lobby phòng mới, là chủ phòng, thấy mã phòng và link mời. |
| AC-ROOM-02 | Mã phòng 6 ký tự Crockford Base32 (không có I, L, O, U), duy nhất trong số phòng đang hoạt động (ADR-0009). |
| AC-ROOM-03 | Lobby hiển thị danh sách người chơi realtime: ai vào/ra thì mọi người thấy trong < 1 s. |
| AC-ROOM-04 | Phòng có tối đa 20 người. Người thứ 21 nhận thông báo "Phòng đã đầy", không vào được. |
| AC-ROOM-05 | Chỉ chủ phòng thấy nút "Bắt đầu"; nút bị khóa khi chưa đủ số người tối thiểu, có ghi chú lý do. |
| AC-ROOM-06 | Khi ván đã bắt đầu, người mới vào bằng link/ID nhận thông báo "Ván đang diễn ra" (MVP không có chế độ xem). |
| AC-ROOM-07 | Chủ phòng rời lobby → quyền chủ phòng chuyển cho người vào sớm nhất còn lại. Phòng `LOBBY` không hoạt động 2 giờ thì bị xoá (GAME_RULES §6). |
| AC-ROOM-08 | Một người không thể ở hai phòng cùng lúc; vào phòng mới thì tự rời phòng cũ (ở lobby) hoặc bị hỏi xác nhận (khi đang chơi). |
| AC-ROOM-09 | Cùng một tài khoản mở 2 tab cùng phòng không tạo 2 người chơi; tab mới thay thế kết nối của tab cũ. |

## 3. Mời người chơi (INVITE)

| ID | Tiêu chí |
|---|---|
| AC-INV-01 | Nút "Sao chép link" sao chép link dạng `https://<domain>/r/<roomId>` vào clipboard và báo "Đã sao chép". |
| AC-INV-02 | Mở link mời khi chưa đăng nhập → qua bước đăng nhập/khách → tự vào đúng phòng đó (không về trang chủ). |
| AC-INV-03 | Mời qua email: nhập 1 hoặc nhiều email; email sai định dạng bị báo lỗi theo từng địa chỉ; email hợp lệ nhận thư có tên người mời và link phòng. |
| AC-INV-04 | Gửi email mời bị giới hạn tần suất (ví dụ ≤ 20 email/người/giờ) để chống spam; vượt giới hạn có thông báo. |
| AC-INV-05 | Link mời tới phòng đã đóng/không tồn tại → trang "Phòng không tồn tại hoặc đã kết thúc" với nút về trang chủ. |
| AC-INV-06 | Nội dung email không chứa HTML/script do người dùng nhập (tên hiển thị được escape). |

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
| AC-GAME-01 | Khi chủ phòng bắt đầu (≥ 8 người), mỗi người thấy **chỉ vai của mình** (sói thấy thêm đồng đội sói). Vai MVP: Dân, Sói, Tiên tri, Bác sĩ. |
| AC-GAME-02 | Ván chạy theo state machine ở GAME_RULES §3: `ROLE_REVEAL → NIGHT → DAY_ANNOUNCE → DAY_DISCUSSION → DAY_VOTE → VOTE_RESULT → NIGHT…` cho tới `ENDED`. Host có thể kết thúc thảo luận sớm. |
| AC-GAME-03 | Mỗi phase có đồng hồ đếm ngược đồng bộ giữa mọi người (lệch ≤ 1 s); hết giờ server tự chuyển phase. |
| AC-GAME-04 | Ban đêm: mic/cam của người không phải sói bị tắt và họ không nghe gì; sói chỉ nói/nghe với nhau. Thực thi bằng quyền LiveKit do server cấp, không chỉ ẩn trên UI (GAME_RULES §5). |
| AC-GAME-05 | Người chết: luôn bị tắt mic, không bỏ phiếu, không dùng kỹ năng; ban ngày nghe/xem được, ban đêm không nghe gì. Vai lộ khi chết nếu `revealRoleOnDeath` bật (mặc định bật, host tắt được ở lobby). |
| AC-GAME-06 | Kết thúc ván: mọi người thấy phe thắng và vai của tất cả người chơi (bất kể `revealRoleOnDeath`); sau 15 s phòng về lobby để chơi lại. |
| AC-GAME-06b | Rời ván giữa chừng = chết (`LEFT`); mất kết nối thì vẫn ở trong ván và chỉ bỏ lượt. |
| AC-GAME-07 | Mọi hành động không hợp lệ gửi lên server (sai phase, sai vai, người chết, mục tiêu không hợp lệ) bị từ chối, state không đổi. |
| AC-GAME-08 | Server không bao giờ gửi vai/hành động đêm của người khác xuống client trước khi ván kết thúc (kiểm bằng cách bắt payload WebSocket). |

## 6. Thoại & hình (RTC)

| ID | Tiêu chí |
|---|---|
| AC-RTC-01 | Vào phòng → được hỏi quyền mic/cam; từ chối vẫn chơi được (chỉ chat/không tiếng). |
| AC-RTC-02 | Bật/tắt mic, cam của chính mình hoạt động ở lobby và ban ngày (khi còn sống). |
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
