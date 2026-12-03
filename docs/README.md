# Tài liệu dự án Ma Sói (Werewolf)

Điểm bắt đầu cho cả team. Đọc theo thứ tự:

| Tài liệu | Nội dung | Chủ sở hữu |
|---|---|---|
| [ARCHITECTURE.md](ARCHITECTURE.md) | Tổng quan hệ thống, thành phần, luồng dữ liệu | Tech Lead |
| [GAME_RULES.md](GAME_RULES.md) | Vai trò MVP, state machine, luật thắng thua | Tech Lead |
| [api/REST.md](api/REST.md) | Hợp đồng REST API (`/api/v1`) | Tech Lead (BE + FE review) |
| [api/WEBSOCKET.md](api/WEBSOCKET.md) | Hợp đồng sự kiện STOMP | Tech Lead (BE + FE review) |
| [TEAM.md](TEAM.md) | Vai trò, quyền sở hữu thư mục, quy trình | Tech Lead |
| [adr/](adr/) | Architecture Decision Records | Tech Lead |
| `qa/` | Test plan, test case | QA |

Hạ tầng (docker-compose, LiveKit, TURN): xem `infra/README.md` (RTC/Infra sở hữu).

## Phạm vi MVP

1. Đăng nhập Google hoặc chơi với tư cách khách (guest).
2. Tạo phòng 8–20 người.
3. Mời bằng cách copy link hoặc mã phòng (người dùng tự gửi qua mạng xã hội).
4. Một ô tìm kiếm duy nhất nhận cả mã phòng lẫn link.
5. Vòng chơi cơ bản: Đêm → Ngày (thảo luận, bỏ phiếu) → lặp đến khi có phe thắng.
6. Voice qua LiveKit (chỉ audio + ảnh đại diện), tự tắt/mở mic theo pha.
7. Quản trò: host chọn một người, bốc thăm, hoặc "Tự động" (hệ thống dẫn bằng chữ).

Ngoài MVP (không làm lúc này): video, mời qua email, quản trò hệ thống nói bằng voice, vai trò mở rộng (Thợ săn, Phù thủy, Cupid...), chat text lưu lịch sử, xếp hạng, bạn bè, replay, nhiều instance BE.
