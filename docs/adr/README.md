# Architecture Decision Records

Mỗi quyết định kiến trúc quan trọng là một file `NNNN-tieu-de.md` theo mẫu: **Bối cảnh / Quyết định / Hệ quả / Phương án đã cân nhắc**. Trạng thái: `Proposed`, `Accepted`, `Superseded by NNNN`. Không sửa ADR đã Accepted; viết ADR mới thay thế.

| # | Quyết định | Trạng thái |
|---|---|---|
| [0001](0001-modular-monolith-spring-boot.md) | Modular monolith Java 21 + Spring Boot 4, package by feature | Accepted |
| [0002](0002-postgresql-flyway.md) | PostgreSQL + Flyway cho dữ liệu bền vững | Accepted |
| [0003](0003-redis-live-game-state.md) | Redis cho trạng thái game đang chơi | Accepted |
| [0004](0004-stomp-over-websocket.md) | STOMP over WebSocket cho sự kiện game | Accepted |
| [0005](0005-auth-google-guest-jwt.md) | Google ID token + guest, JWT của hệ thống | Accepted |
| [0006](0006-livekit-sfu-turn.md) | LiveKit SFU + TURN cho voice/video | Accepted |
| [0007](0007-frontend-stack.md) | React + TS + Vite, Tailwind + shadcn/ui, TanStack Query, Zustand | Accepted |
| [0008](0008-server-authoritative-engine.md) | Game engine do server quyết định, timer phía server | Accepted |
| [0009](0009-room-code-format.md) | Mã phòng 6 ký tự Crockford | Accepted |
