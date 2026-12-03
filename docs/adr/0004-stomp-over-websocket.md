# 0004 — STOMP over WebSocket cho sự kiện game

Trạng thái: Accepted · 2026-12-03

## Bối cảnh
Cần đẩy sự kiện realtime: công khai cho cả phòng và riêng cho từng người (vai trò, kết quả soi, chat sói).

## Quyết định
Spring WebSocket + STOMP, endpoint `/ws`, không SockJS. Simple in-memory broker ở MVP. Topic công khai `/topic/rooms/{code}`, sự kiện riêng qua user destination `/user/queue/events`. Xác thực JWT ở `CONNECT`, kiểm tra quyền ở `SUBSCRIBE`. Hợp đồng ở `docs/api/WEBSOCKET.md`.

## Hệ quả
- Spring hỗ trợ sẵn routing theo user, interceptor bảo mật, `@MessageMapping`.
- Khi nhiều instance: chuyển sang broker relay (RabbitMQ STOMP) mà không đổi hợp đồng client.
- Bắt đầu ván và các thao tác ngoài ván dùng REST để có mã lỗi HTTP rõ ràng.

## Phương án đã cân nhắc
- WebSocket thuần + giao thức tự định nghĩa: linh hoạt nhưng phải tự làm routing/ack.
- Server-Sent Events + REST: không đủ cho chat sói hai chiều, thêm độ trễ.
