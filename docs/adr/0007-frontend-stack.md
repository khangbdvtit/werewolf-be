# 0007 — Frontend stack

Trạng thái: Accepted · 2026-12-03

## Quyết định
React + TypeScript + Vite; Tailwind CSS + shadcn/ui; React Router; TanStack Query cho REST (cache, retry, refresh token); Zustand cho trạng thái realtime của phòng/ván (được cập nhật từ sự kiện STOMP); `@stomp/stompjs`; `livekit-client` + `@livekit/components-react`.

## Quy ước
- Dữ liệu server qua REST → TanStack Query. Sự kiện WebSocket → reducer thuần trong Zustand store (`applyEvent(state, envelope)`), test được không cần DOM.
- Kiểu TS cho API viết tay khớp `docs/api/*` (sinh từ OpenAPI: sau MVP).
- Route: `/`, `/login`, `/r/:code` (link mời), `/r/:code/play`.

## Phương án đã cân nhắc
- Next.js: SSR không cần cho game realtime sau đăng nhập.
- Redux Toolkit: nặng hơn Zustand cho nhu cầu hiện tại.
