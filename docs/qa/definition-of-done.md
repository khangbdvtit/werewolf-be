# Definition of Done & checklist review PR

Áp dụng cho mọi agent và mọi PR ở werewolf-be và werewolf-fe.

## 1. Definition of Done (một user story / task)

Một việc chỉ được coi là **Done** khi đủ tất cả:

1. **Đúng yêu cầu:** mọi AC liên quan trong `acceptance-criteria.md` đạt; ID AC được ghi trong PR.
2. **Có test:**
   - Logic mới có unit test (game engine: mọi nhánh luật mới có case trong `game-rules-test-cases.md` + test cùng ID).
   - API/WebSocket mới có integration test (Testcontainers).
   - Luồng người dùng mới thuộc bộ E2E MVP có/được cập nhật test Playwright.
   - Bug fix có regression test tái hiện lỗi.
3. **CI xanh:** build, lint, format, unit, integration, E2E (Chromium). Không có test bị `@Disabled` / `.skip` mà không có issue đi kèm.
4. **Không giảm coverage:** game engine ≥ 90%, phần còn lại không giảm so với nhánh chính.
5. **Bảo mật:** không lộ thông tin bí mật của game; đầu vào được kiểm ở server; không commit secret; quét phụ thuộc không có High/Critical mới.
6. **Hợp đồng API:** thay đổi REST/WS được cập nhật trong tài liệu API (OpenAPI / mô tả event) và FE/BE thống nhất; thay đổi phá vỡ phải được ghi rõ.
7. **DB:** thay đổi schema đi qua migration, chạy sạch trên DB rỗng và trên DB có dữ liệu cũ.
8. **Có thể quan sát:** log có roomId/gameId cho luồng mới; lỗi được log ở mức phù hợp, không log token/email đầy đủ.
9. **UI (FE):** chạy được trên desktop và mobile viewport; có trạng thái loading/lỗi; dùng được bằng bàn phím cho các nút chính; văn bản tiếng Việt.
10. **Review:** ít nhất 1 reviewer duyệt; với thay đổi luật chơi hoặc WebSocket thì QA cũng review.
11. **Demo được:** chạy local bằng docker compose theo README mà không cần bước thủ công ẩn.

## 2. Checklist cho người mở PR

Dán vào mô tả PR:

```markdown
## Mô tả
<!-- Làm gì, vì sao. Liên kết issue. -->

## AC / test case liên quan
<!-- vd: AC-ROOM-04, GR_VOTE_02 -->

## Kiểm thử
- [ ] Unit test
- [ ] Integration test (Testcontainers)
- [ ] E2E (nếu đổi luồng người dùng)
- [ ] Đã chạy local toàn bộ test liên quan
- [ ] Bug fix có regression test

## Rủi ro
- [ ] Đổi hợp đồng API/WS (ghi rõ)
- [ ] Đổi schema DB (có migration)
- [ ] Đổi luật chơi (đã cập nhật game-rules-test-cases.md)
- [ ] Ảnh hưởng hiệu năng phòng 20 người (đã chạy load test L1)
```

## 3. Checklist cho reviewer

### Chung
- [ ] PR nhỏ, một mục đích (đề xuất < 400 dòng thay đổi, không tính file sinh tự động).
- [ ] Tên, cấu trúc theo quy ước dự án; không có code chết, log debug, TODO không có issue.
- [ ] Test kiểm hành vi (không chỉ gọi hàm cho có coverage); test tất định (không `sleep`, không phụ thuộc thứ tự, random có seed).
- [ ] Xử lý lỗi rõ ràng, thông báo cho người dùng dễ hiểu.

### Backend
- [ ] Mọi input từ client được kiểm (Bean Validation) và danh tính lấy từ token, không từ payload.
- [ ] Luật chơi nằm trong game engine, không rải rác ở controller/handler.
- [ ] Event gửi xuống client được lọc theo người nhận (không broadcast state đầy đủ).
- [ ] Thao tác đồng thời (bỏ phiếu, join phòng, chuyển phase) an toàn: lock/transaction/atomic Redis phù hợp; có test race nếu cần.
- [ ] Không có truy vấn N+1; truy vấn mới có index nếu cần.
- [ ] Timer phase do server sở hữu; không tin thời gian từ client.

### Frontend
- [ ] Không suy luận/ lưu thông tin bí mật ở client; chỉ hiển thị từ event server.
- [ ] Xử lý mất kết nối WebSocket/LiveKit: hiển thị trạng thái, tự kết nối lại.
- [ ] Dọn listener, track media, subscription khi unmount.
- [ ] Không dùng `dangerouslySetInnerHTML` với dữ liệu người dùng.
- [ ] Responsive và có `aria-label` cho nút chỉ có icon.

### RTC / hạ tầng
- [ ] Token LiveKit tạo ở server, thời hạn ngắn, quyền đúng theo trạng thái người chơi.
- [ ] Tắt mic ban đêm/người chết được thực thi ở server (cập nhật quyền), không chỉ ở UI.
- [ ] Secret (LiveKit API key, Google client secret, SMTP) lấy từ biến môi trường, không có trong repo.

## 4. Quy trình QA cho mỗi PR

1. Kiểm PR có ghi AC/GR ID và có test tương ứng.
2. Với PR đụng game engine/WS: đọc test, đối chiếu với `game-rules-test-cases.md`, thêm case nếu thiếu.
3. Chạy E2E liên quan trên môi trường local nếu CI chưa đủ.
4. Ghi kết quả review; bug tìm thấy được gắn mức S1/S2/S3 (xem README mục 4).
