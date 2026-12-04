# Tài liệu dự án Ma Sói (Werewolf)

Điểm bắt đầu cho cả team. Đọc theo thứ tự:

| Tài liệu | Nội dung | Chủ sở hữu |
|---|---|---|
| [ARCHITECTURE.md](ARCHITECTURE.md) | Tổng quan hệ thống, thành phần, luồng dữ liệu | Tech Lead |
| [GAME_RULES.md](GAME_RULES.md) | Luật chơi, vai, state machine (nguồn sự thật duy nhất về luật) | Tech Lead |
| [api/REST.md](api/REST.md) | Hợp đồng REST API (`/api/v1`) | Tech Lead (BE + FE review) |
| [api/WEBSOCKET.md](api/WEBSOCKET.md) | Hợp đồng sự kiện STOMP | Tech Lead (BE + FE review) |
| [TEAM.md](TEAM.md) | Vai trò, quyền sở hữu thư mục, quy trình | Tech Lead |
| [adr/](adr/) | Architecture Decision Records | Tech Lead |
| `qa/` | Test plan, test case | QA |

Hạ tầng (docker-compose, LiveKit, TURN): xem `infra/README.md` (RTC/Infra sở hữu).

## Phạm vi MVP

Đăng nhập Google/khách; tạo phòng 8–20 người có tên, mật khẩu tuỳ chọn; mời bằng link hoặc mã; một ô tìm nhận cả mã lẫn link; host chọn số lượng vai; vòng chơi đầy đủ với 8 vai (GAME_RULES §1); quản trò người hoặc tự động; khán giả; voice chỉ audio.

Ngoài MVP: video, mời qua email, quản trò nói bằng voice, Cupid/Già làng..., lưu lịch sử chat/ván, xếp hạng, bạn bè, nhiều instance BE.
