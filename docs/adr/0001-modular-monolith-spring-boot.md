# 0001 — Modular monolith Java 21 + Spring Boot 4

Trạng thái: Accepted · 2026-12-03

## Bối cảnh
Team nhỏ, MVP, tải dự kiến vài chục phòng đồng thời. Cần REST, WebSocket, bảo mật, DB trong một hệ sinh thái quen thuộc.

## Quyết định
Một ứng dụng Spring Boot 4.2 (Java 21, Maven wrapper), package by feature: `auth`, `user`, `room`, `game`, `rtc`, `common`. Giao tiếp giữa feature qua service công khai hoặc Spring `ApplicationEvent`, không truy cập repository của feature khác.

## Hệ quả
- Một artifact để build, deploy, debug. Virtual threads (Java 21) cho I/O.
- Ranh giới feature rõ để tách service sau nếu cần (khả năng cao nhất: `game`).
- Một instance ở MVP; mở rộng ngang cần thêm broker relay (xem 0004).

## Phương án đã cân nhắc
- Microservices: quá nặng cho MVP.
- Spring Boot 3.x: đề bài ban đầu chọn 3, nhưng nhánh 3.x đã hết hỗ trợ OSS (6/2026) và Spring Initializr chỉ còn 4.x; khác biệt với code mới là nhỏ (Jackson 3, starter tách module).
- Node.js/Socket.IO: hợp realtime nhưng team chọn Java/Spring.
