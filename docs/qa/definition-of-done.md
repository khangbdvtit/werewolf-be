# Definition of Done & checklist review PR

Áp dụng cho mọi PR ở werewolf-be và werewolf-fe.

## 1. Definition of Done

1. **Đúng yêu cầu:** mọi AC liên quan đạt; ID AC/GR ghi trong PR.
2. **Có test:** logic mới có unit test (luật chơi mới có case `GR_*` + test cùng ID); API/WS mới có integration test; luồng thuộc bộ E2E tối thiểu có Playwright; bug fix có regression test.
3. **CI xanh:** build, lint, format, unit, integration, E2E Chromium. Không `@Disabled`/`.skip` nếu không có issue đi kèm.
4. **Coverage:** engine ≥ 90%, phần còn lại không giảm.
5. **Bảo mật:** không lộ thông tin bí mật; kiểm đầu vào ở server; không commit secret; quét phụ thuộc không có High/Critical mới.
6. **Hợp đồng API:** `docs/api/` cập nhật cùng PR; thay đổi phá vỡ ghi rõ.
7. **DB:** đổi schema qua Flyway, chạy sạch trên DB rỗng và DB có dữ liệu cũ.
8. **Log:** có roomId/gameId; không log token, mật khẩu, email đầy đủ.
9. **FE:** desktop + mobile (từ 320 px); có trạng thái loading/lỗi; nút chính dùng được bằng bàn phím; chữ tiếng Việt.
10. **Review:** ≥ 1 reviewer; đổi luật chơi hoặc WebSocket thì QA cũng review.
11. **Chạy được local** theo README, không bước ẩn.

## 2. Mẫu mô tả PR

```markdown
## Mô tả
<!-- Làm gì, vì sao, issue liên quan -->

## AC / test case liên quan
<!-- vd: AC-ROOM-04, GR_VOTE_02 -->

## Kiểm thử
- [ ] Unit  - [ ] Integration (Testcontainers)  - [ ] E2E (nếu đổi luồng người dùng)
- [ ] Bug fix có regression test

## Rủi ro
- [ ] Đổi hợp đồng API/WS  - [ ] Đổi schema DB  - [ ] Đổi luật chơi (đã sửa GAME_RULES + game-rules-test-cases)
- [ ] Ảnh hưởng hiệu năng phòng 20 người (đã chạy L1)
```

## 3. Checklist reviewer

**Chung:** PR nhỏ, một mục đích (< 400 dòng, không tính file sinh); không code chết, log debug, TODO thiếu issue; test kiểm hành vi, tất định (không `sleep`, random có seed); lỗi có thông báo dễ hiểu.

**Backend:**
- Input kiểm bằng Bean Validation; danh tính lấy từ token, không từ payload.
- Luật chơi nằm trong engine, không rải ở controller/handler.
- Event lọc theo người nhận; không broadcast state đầy đủ (trừ `NARRATOR_VIEW`/`SPECTATOR_VIEW` gửi riêng).
- Thao tác đồng thời (bầu, lấy thẻ, join, chuyển pha) chạy trong lock phòng; có test race khi cần.
- Không N+1; truy vấn mới có index nếu cần. Timer pha do server sở hữu.

**Frontend:**
- Không suy luận/lưu thông tin bí mật; chỉ hiển thị từ event server.
- Mất kết nối WS/LiveKit: hiện trạng thái, tự nối lại, `sync` khi hổng `seq`.
- Dọn listener, track media, subscription khi unmount.
- Không `dangerouslySetInnerHTML` với dữ liệu người dùng; nút chỉ có icon có `aria-label`.

**RTC / hạ tầng:**
- Token LiveKit tạo ở server, hạn ngắn, quyền theo trạng thái (sống/chết, ngày/đêm, bị câm).
- Tắt mic ban đêm/người chết/bị câm thực thi ở server, không chỉ ở UI.
- Secret (LiveKit, Google, DB) lấy từ biến môi trường.

## 4. QA review mỗi PR

1. PR có ID AC/GR và test tương ứng.
2. PR đụng engine/WS: đối chiếu test với `game-rules-test-cases.md`, bổ sung case nếu thiếu.
3. Chạy E2E liên quan local nếu CI chưa phủ.
4. Bug tìm thấy gắn mức S1/S2/S3 (README §4).
