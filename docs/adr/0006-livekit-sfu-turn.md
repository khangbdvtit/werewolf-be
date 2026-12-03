# 0006 — LiveKit SFU + TURN cho voice/video

Trạng thái: Accepted · 2026-12-03

## Bối cảnh
Phòng 8–20 người có voice (MVP chỉ audio, sau này có thể thêm video). Mesh P2P không chịu nổi ở 20 người. Cần tắt/mở nghe-nói theo pha (ban đêm chỉ sói nghe nhau).

## Quyết định
- LiveKit SFU tự host (Docker ở dev). Mỗi phòng game ↔ hai LiveKit room: `room-{code}` (chung) và `room-{code}-wolves` (chỉ Sói có token); identity = `userId`.
- BE (`rtc` package) cấp access token và, khi đổi pha, gọi LiveKit server API (`UpdateParticipant` với `canPublish`/`canSubscribe`, `RemoveParticipant`) để áp quy tắc ở GAME_RULES.md §5. Tách kênh Sói thành room riêng vì LiveKit không có ACL subscribe theo track do server ép buộc. Client không tự quyết quyền.
- TURN (coturn hoặc TURN tích hợp của LiveKit) cho mạng chặn UDP ở production.

## Hệ quả
- Bảo mật kênh sói phụ thuộc server: kể cả client bị sửa cũng không nhận được track sói.
- Thêm một dịch vụ cần vận hành; chi tiết ở `infra/README.md`.

## Phương án đã cân nhắc
- Mesh WebRTC tự làm: không mở rộng được tới 20 người.
- Dịch vụ trả phí (Agora, Daily): nhanh nhưng tốn chi phí, khó kiểm soát quyền theo pha.
- mediasoup/Janus: linh hoạt hơn nhưng nhiều việc hơn LiveKit.
