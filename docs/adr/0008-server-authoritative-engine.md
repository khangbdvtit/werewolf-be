# 0008 — Game engine do server quyết định

Trạng thái: Accepted · 2026-12-03

## Bối cảnh
Ma sói dựa vào thông tin ẩn. Mọi logic ở client đều có thể bị đọc/sửa.

## Quyết định
- Server giữ toàn bộ trạng thái và quyết định mọi chuyển pha, theo timer phía server. Client gửi ý định, nhận sự kiện.
- Engine là code thuần (không phụ thuộc Spring/Redis): `GameState apply(GameState, Command, Clock)` trả về state mới + danh sách sự kiện. Lớp service lo lock, lưu Redis, phát STOMP, hẹn timer.
- Mỗi vai là một `RoleBehavior` (hành động đêm hợp lệ, cách giải quyết) để thêm vai mới không sửa state machine.
- Sự kiện gửi đi được lọc theo người nhận (không bao giờ lộ vai người khác).

## Hệ quả
- Engine test đơn vị dễ, xác định được (inject `Clock` và `Random`).
- Client chỉ hiển thị; đồng hồ đếm ngược dựa trên `endsAt` từ server.
