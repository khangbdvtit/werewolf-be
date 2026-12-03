# 0009 — Mã phòng

Trạng thái: Accepted · 2026-12-03

## Quyết định
- Mã phòng 6 ký tự từ bảng Crockford Base32 bỏ ký tự dễ nhầm (`0123456789ABCDEFGHJKMNPQRSTVWXYZ`, không có I, L, O, U), sinh bằng `SecureRandom`. ~1 tỷ tổ hợp; kiểm tra trùng khi tạo.
- Mã là định danh công khai duy nhất dùng trong URL/API; khoá nội bộ là UUID.
- Link mời: `{APP_FE_BASE_URL}/r/{code}`.
- Chuẩn hoá đầu vào: bỏ khoảng trắng và `-`, upper-case, đổi `O→0`, `I/L→1`.
- `GET /rooms/lookup?q=` nhận mã hoặc link (path `/r/{code}` hoặc query `room`).

## Hệ quả
Mã đọc được qua điện thoại/voice. Mã của phòng đã đóng có thể được dùng lại sau khi hết TTL.
