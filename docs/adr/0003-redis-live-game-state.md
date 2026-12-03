# 0003 — Redis cho trạng thái game đang chơi

Trạng thái: Accepted · 2026-12-03

## Bối cảnh
Trạng thái ván thay đổi liên tục (vài lần mỗi giây khi bầu), sống ngắn (≤ 1 giờ), cần sống sót qua restart BE và sẵn cho việc chạy nhiều instance sau này.

## Quyết định
Redis 7 lưu phòng đang mở và `GameState` (JSON, có `version`). Mọi thay đổi của một phòng chạy tuần tự qua lock theo phòng trong BE; ghi Redis sau mỗi thay đổi. Deadline pha (`endsAt`) lưu trong state để khôi phục timer khi restart. Cấu trúc key ở GAME_RULES.md §6.

## Hệ quả
- Đọc/ghi nhanh, TTL tự dọn phòng bỏ hoang.
- Mất dữ liệu Redis = mất ván đang chơi (chấp nhận ở MVP; bật AOF ở production).
- Khi chạy nhiều instance cần lock phân tán hoặc gán phòng cho instance — để sau.

## Phương án đã cân nhắc
- Chỉ giữ trong RAM: đơn giản nhất nhưng mất ván mỗi lần deploy.
- Lưu Postgres: ghi quá dày, không cần bền vững lâu dài.
