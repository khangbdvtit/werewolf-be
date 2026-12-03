# 0005 — Đăng nhập Google ID token + guest, JWT của hệ thống

Trạng thái: Accepted · 2026-12-03

## Bối cảnh
Người chơi muốn vào nhanh qua link mời. Cần cả đăng nhập Google và chơi không tài khoản.

## Quyết định
- FE lấy Google **ID token** (Google Identity Services) và gửi BE; BE verify (chữ ký JWKS của Google, `iss`, `aud` = `GOOGLE_CLIENT_ID`, `exp`) bằng Spring Security `NimbusJwtDecoder` hoặc `google-api-client`. Không dùng OAuth redirect flow phía server.
- Guest: `POST /auth/guest` tạo user `GUEST` chỉ có tên hiển thị.
- BE phát JWT của riêng mình (HS256, `JWT_SECRET`), access 15 phút; refresh token opaque 30 ngày, lưu hash SHA-256 trong DB, xoay vòng và phát hiện dùng lại.
- API là stateless resource server (`spring-boot-starter-oauth2-resource-server`).

## Hệ quả
- FE lưu access token trong bộ nhớ, refresh token trong `localStorage` (chấp nhận ở MVP; cân nhắc cookie HttpOnly khi có cùng domain).
- Guest mất tài khoản nếu xoá trình duyệt. Nâng cấp guest → Google: sau MVP.

## Phương án đã cân nhắc
- Session cookie + OAuth2 login phía server: khó dùng cho WebSocket và FE tách domain.
- Firebase Auth/Auth0: thêm phụ thuộc bên ngoài, không cần thiết.
